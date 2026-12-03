# Seguridad y privacidad

La aplicación no necesita claves de API, cuentas ni un backend propio. Las peticiones de feeds, artículos e imágenes se realizan directamente a las fuentes.

No publiques archivos `.env`, `local.properties`, keystores, contraseñas de firma, bases de datos del dispositivo ni copias de seguridad. Las exclusiones de Git cubren estos archivos, la configuración del IDE, las cachés, los APK/AAB y los directorios de compilación.

La firma de distribución se configura exclusivamente con variables de entorno. La clave privada no forma parte del código ni de la APK; la APK contiene únicamente el certificado público necesario para verificar la firma. Guarda una copia privada y segura de la clave y su contraseña: las actualizaciones deben conservar la misma firma.

Para comunicar una vulnerabilidad, usa la comunicación privada de vulnerabilidades de GitHub si está habilitada en este repositorio. No incluyas credenciales ni datos de lectura personales en issues públicos.
