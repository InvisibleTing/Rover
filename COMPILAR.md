# Compilar y publicar Rover con GitHub Actions

## 1. Crear el repositorio (una vez)

1. En GitHub crea un repositorio **público** llamado `Rover` en tu cuenta `InvisibleTing`
   (las actualizaciones automáticas de la app leen `InvisibleTing/Rover`).
2. Sube todo el contenido de esta carpeta (no subas `rover.jks` ni `SECRETOS.txt`).

## 2. Agregar la llave de firma (una vez)

En el repositorio: **Settings → Secrets and variables → Actions → New repository secret**.
Crea estos 4 secretos con los valores de `SECRETOS.txt`:

| Secreto | Valor |
|---|---|
| `SIGNING_KEY` | todo el texto de `SIGNING_KEY.txt` |
| `ALIAS` | `rover` |
| `KEY_STORE_PASSWORD` | la contraseña de `SECRETOS.txt` |
| `KEY_PASSWORD` | la misma contraseña |

Guarda `rover.jks` y `SECRETOS.txt` fuera del repositorio. Todas las versiones deben firmarse con la
misma llave para que se instalen encima de la anterior.

## 3. Publicar una versión

1. En `app/build.gradle.kts` sube la versión (`versionMinor`/`versionPatch`) y `versionCode`
   (por ejemplo 0.1.0 → `1000`, 0.1.1 → `1010`, 0.2.0 → `2000`; siempre múltiplos de 10).
2. (Opcional) Escribe las novedades en `novedades/vX.Y.Z.md`; ese texto aparece en el release y
   en el aviso de actualización dentro de la app.
3. Pestaña **Actions → Publicar Rover → Run workflow**.
   En ~10–15 minutos aparece el release `vX.Y.Z` con los APK
   (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64` y `universal`).

Si la compilación falla, abre el registro del paso en rojo y copia el error.
