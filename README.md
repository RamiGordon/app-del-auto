# App del Auto

App de Android para llevar el auto en un solo lugar: nafta, service, papeles y gastos, con avisos
antes de cada vencimiento. Los datos se guardan en el celular y la app funciona sin señal.

## Módulos

- `:domain`: reglas de negocio en Kotlin puro (estados, urgencia, km por día, consumo, avisos). No conoce Android.
- `:data`: guardado del estado en un archivo JSON dentro del almacenamiento privado de la app.
- `:app`: pantallas (Jetpack Compose), alarma diaria de las 12:00 y notificaciones.

## Compilar

Hace falta Android Studio (trae Java) y el SDK de Android con la plataforma 37.

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew :domain:test :data:test      # pruebas de reglas y datos
./gradlew :app:assembleDebug           # APK de prueba
./gradlew :app:assembleRelease         # APK de producción (necesita keystore.properties)
```

## Versión de producción

Se firma con un keystore propio. El archivo `keystore.properties` y el `.jks` **no se suben al
repositorio** (están en `.gitignore`):

```properties
storeFile=release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Perder el keystore impide actualizar la app instalada: guardá una copia fuera de la Mac.
