# Nota de entrega — José Rivero (1133855)

1. **Decisión:** `PanelState` guardaba una copia del robot seleccionado (`detail: Robot?`). La reemplacé por su identidad (`selectedId`) y en el ViewModel derivo la ficha, la lista filtrada (`visible`) y las marcas desde una única fuente: `rows`.
2. **Síntoma que la motivó:** con G1-02 abierto en la ronda A, al actualizar a B la ficha seguía en "Recepción 76 %", y la ficha de una unidad que desaparecía de la ronda quedaba abierta.
3. **Complementos:** la validación 0..100 vive en `FleetRepository`, antes de `replace()` (frontera API → SQLite). Las revisiones se guardan en la tabla `inspected` (BD v2, PK `id` + `CONFLICT_IGNORE`), así que `replace()` no las borra y marcar dos veces no cambia nada.
4. **Prueba 1:** simulador en `a`, abrir G1-02, cambiar a `b` y Actualizar → la ficha muestra "Ascensor · 22 %". Con GO2-07 abierto (no está en `b`) → la ficha se cierra.
5. **Prueba 2:** simulador en `invalida` (AMR-03 con 145 %), Actualizar → "Ronda rechazada…" y se conservan las 3 unidades de A. Cerrar y reabrir la app → "Copia local" con la ronda A.
6. **Entorno:** el repo venía con los archivos sueltos en la raíz. Los moví a `app/src/main` con `git mv`, sin cambios de código, y compilé con JDK 17. Las capturas están en `capturas/`.
