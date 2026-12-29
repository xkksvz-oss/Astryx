# ASTRYX | Monitor de Gamertags de 3 letras

Este monitor se ejecuta en GitHub Actions, así que no depende de que Winlator o el teléfono permanezcan abiertos.

## Qué revisa

- Usa la lista limitada de `candidates.txt` (50 nombres de tres letras).
- Consulta las páginas públicas de búsqueda de `xboxgamertag.com`.
- Espera 3 segundos entre solicitudes y hace una pausa adicional de 60 segundos después de 25 consultas.
- Se detiene ante respuestas HTTP 403 o 429, o si el servidor falla.
- Si la página muestra la misma señal de disponibilidad que buscaba el ejecutable original, crea una incidencia de GitHub asignada al propietario del repositorio.

## Ejecución

En GitHub abre **Actions → 3-letter Gamertag monitor → Run workflow**.

También está programado para ejecutarse aproximadamente cada seis horas. GitHub puede retrasar los trabajos programados cuando hay mucha carga.

## Notificaciones

Cuando aparece un posible resultado, el workflow abre una incidencia y la asigna al propietario del repositorio. Activa las notificaciones de GitHub en el teléfono y asegúrate de recibir avisos de incidencias asignadas.

Los resultados de cada ejecución quedan en los logs y en un artefacto descargable llamado `gamertag-monitor-results`.

## Límites y precisión

- La comprobación usa un sitio de terceros, no una API oficial de Microsoft/Xbox.
- “Posiblemente disponible” no significa que Microsoft lo vaya a aceptar. Confirma el nombre en Xbox antes de cambiarlo.
- Esta versión revisa solo la lista de 50 candidatos; no hace un barrido exhaustivo de las 17,576 combinaciones posibles.
- No pide ni almacena contraseñas, tokens ni datos de tu cuenta Xbox.
