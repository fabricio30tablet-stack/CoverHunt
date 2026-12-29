# CoverHunt Mobile

Aplicación Android para enviar imágenes desde un teléfono a una R36 Ultra por SSH/SFTP.

## Valores iniciales
- Host: 192.168.100.25
- Usuario: ark
- Puerto: 22
- Destino remoto: /roms/ports/coverhunt/mis_imagenes/

## Requisitos
- Android Studio
- JDK 17
- Android SDK 36

Abre este repositorio en Android Studio, sincroniza Gradle y genera el APK desde **Build > Build APK(s)**.

## Uso
1. Conecta el teléfono y la R36 Ultra a la misma red.
2. Selecciona una o varias imágenes.
3. Introduce la contraseña SSH.
4. En el primer intento, la app muestra la huella SHA-256 de la consola y bloquea el envío.
5. Verifica la huella directamente en la R36 Ultra y pégala en el campo correspondiente.
6. Pulsa **Enviar a mi R36 Ultra**.

La carpeta remota debe existir y el usuario SSH debe tener permisos de escritura.

## Seguridad
La conexión usa fijación de huella SSH SHA-256. No aceptes una huella que no hayas verificado directamente en la consola. La contraseña no se guarda en preferencias; permanece en memoria mientras la app está abierta.

## Estado de compilación
La verificación de compilación se ejecuta automáticamente mediante GitHub Actions en cada push a `main`.

La verificación SSH implementa también la consulta de algoritmos existentes requerida por SSHJ.


Interfaz visual actualizada: panel oscuro con acentos rosa neón, tarjetas de conexión y selección de imágenes, y estado de transferencia mejorado.


Icono de la aplicación actualizado con la ilustración de Nicole Demara para CoverHunt R36 Ultra.
