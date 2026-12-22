# Sereno — launcher minimalista para Android

Negro puro, texto blanco, tipografía Montserrat. Sin íconos de apps.

## Páginas

| Deslizar | Qué aparece |
|---|---|
| (inicio) | Hora y fecha dentro de un círculo fino que es la batería (se borra en sentido antihorario al bajar), próxima alarma, tus apps favoritas, teléfono y cámara abajo |
| ← (dedo hacia la izquierda) | Menú de apps: buscador, ajustes, instaladas recientemente, carpetas (con cuántas apps tienen), lista A–Z con índice de letras |
| → (dedo hacia la derecha) | Widgets: agenda, calendario, nota, tareas y cualquier widget de Android, pintado en blanco y negro |

Los lados se pueden invertir en Ajustes → Gestos.

## Gestos y toques

- **Hora** → alarmas. **Fecha** → calendario. **Resto del círculo** → uso de batería.
- **Deslizar ↓** en el inicio → notificaciones. **Deslizar ↑** → menú de apps con el teclado abierto.
- **Mantener presionada una app** → agregar/quitar del inicio, subir/bajar, mover a carpeta, renombrar, ocultar, información, desinstalar.
- **Mantener presionado el fondo del inicio** → elegir apps de inicio, ajustes.
- **Mantener presionada una carpeta** → renombrar o eliminar.
- **Mantener presionado un widget** → subir, bajar, más alto/bajo, colores (monocromo, invertido u originales), quitar. En el de tareas, también borrar las hechas.
- Al abrir una app el teléfono da una vibración corta (si la respuesta táctil está activada en Android).
- **Botón de inicio** o **atrás** → vuelve al inicio.

## Compilar

```sh
./gradlew assembleRelease
# APK: app/build/outputs/apk/release/app-release-unsigned.apk (sin firmar)
```

También lo compila GitHub Actions (`.github/workflows/apk.yml`) en cada push:
el APK queda como artefacto `sereno-apk` del run. En `main`, además, cada compilación se publica
como versión (release `vN`, con `sereno.apk`), numerada con el número del run.

## Actualizar

**Ajustes → sistema → Actualizar Sereno** busca la última versión publicada, la baja y la instala
encima. Sereno también se fija solo cada algunas horas: cuando hay una nueva aparece un punto sobre
el engranaje del menú de apps (arriba, junto a la lupa). La primera vez Android pide permitirle a Sereno instalar apps; desde
la segunda actualización puede instalarse sin preguntar.

Capturas de cada pantalla sin teléfono (Robolectric): `./gradlew testDebugUnitTest` → `captures/`.

## Firma

La llave privada **no** está en el repo: vive en el secreto `SERENO_KEY` de GitHub Actions, que solo
usa el paso que publica en `main`. Sin ella no se puede sacar una versión que Android acepte como
actualización, así que guardá una copia. Las versiones hasta la v6 usaron una llave que era pública;
`firma/linaje.bin` hace que la nueva se instale encima sin perder datos. Hace falta Android 9 o más.

La tipografía Montserrat se distribuye bajo la SIL Open Font License (`FONT_LICENSE_OFL.txt`).
