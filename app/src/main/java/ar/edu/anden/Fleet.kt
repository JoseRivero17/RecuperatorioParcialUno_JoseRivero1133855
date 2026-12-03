package ar.edu.anden

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET

data class Robot(val id: String, val sector: String, val battery: Int)

class InvalidRoundException(message: String) : Exception(message)

interface FleetApi {
    @GET("fleet") suspend fun read(): List<Robot>
}

class FleetStore(context: Context) : SQLiteOpenHelper(context, "anden.db", null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE fleet(id TEXT PRIMARY KEY, sector TEXT NOT NULL, battery INTEGER NOT NULL)")
        db.execSQL("INSERT INTO fleet VALUES ('DEMO-01','Taller (muestra)',68)")
        createInspected(db)
    }
    // v2 agrega las inspecciones. Tabla aparte: replace() vacía fleet en cada ronda y no debe borrarlas.
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createInspected(db)
    }
    private fun createInspected(db: SQLiteDatabase) =
        db.execSQL("CREATE TABLE IF NOT EXISTS inspected(id TEXT PRIMARY KEY)")

    fun inspected(): Set<String> = readableDatabase.rawQuery("SELECT id FROM inspected", null).use { cursor ->
        buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
    }

    // La PK sobre id + CONFLICT_IGNORE hacen que marcar dos veces tenga el mismo efecto que marcar una.
    fun markInspected(id: String) {
        val values = ContentValues().apply { put("id", id) }
        writableDatabase.insertWithOnConflict("inspected", null, values, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun read(): List<Robot> = readableDatabase.rawQuery(
        "SELECT id,sector,battery FROM fleet ORDER BY id", null
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(Robot(cursor.getString(0), cursor.getString(1), cursor.getInt(2)))
        }
    }

    fun replace(rows: List<Robot>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("fleet", null, null)
            rows.forEach { robot ->
                val values = ContentValues().apply {
                    put("id", robot.id)
                    put("sector", robot.sector)
                    put("battery", robot.battery)
                }
                db.insertOrThrow("fleet", null, values)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}

class FleetRepository(context: Context) {
    private val store = FleetStore(context)
    private val api = Retrofit.Builder().baseUrl("http://localhost:8765/")
        .addConverterFactory(GsonConverterFactory.create()).build().create(FleetApi::class.java)

    fun local() = store.read()
    fun inspected() = store.inspected()
    fun markInspected(id: String) = store.markInspected(id)
    // La respuesta de la API es entrada externa: se valida antes de tocar la copia local.
    suspend fun refresh(): List<Robot> {
        val incoming = api.read()
        val invalid = incoming.firstOrNull { it.battery !in 0..100 }
        if (invalid != null) throw InvalidRoundException(
            "Ronda rechazada: ${invalid.id} informa batería ${invalid.battery} % (fuera de 0..100). Se conserva la última copia válida."
        )
        store.replace(incoming)
        return local()
    }
    fun close() = store.close()
}
