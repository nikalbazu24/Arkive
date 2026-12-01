# Arkive

Gestor de archivos y descompresor pensado para consolas Android (AYN Thor, Odin y similares).

- **Extrae tus juegos directo en su carpeta**: detecta la consola por el contenido del comprimido y sugiere `ROMs/<consola>`.
- **7z, RAR, ZIP, TAR, GZ y más**, en segundo plano aunque apagues la pantalla.
- **Comprime** en `.zip` (con contraseña AES-256) o `.7z`.
- **Menú de consolas**: emuladores instalados y carpetas de juegos a un toque.
- **Herramientas**: analizar espacio, duplicados, papelera, verificar BIOS, respaldar partidas y pasar todo a una microSD nueva.
- **Personalizable**: 8 colores de acento y 3 fondos (Noche, Grafito, Negro OLED).

Cada cambio en `main` se compila solo y se publica en **Releases**. La app avisa cuando hay versión nueva.

### Reporte de errores
Si la app se cierra o falla una extracción, guarda un reporte. Si se configura el secreto `ARKIVE_REPORT_URL`
(por ejemplo, una app de Google Apps Script), los reportes llegan solos; si no, la app ofrece enviarlo como Issue de GitHub.
