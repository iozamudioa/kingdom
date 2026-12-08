# Audience: estados de acceso

Los intentos de acceso se guardan en la colección `kingdom_audience_states` de la
misma base MongoDB de Bastion. Así sobreviven reinicios y pueden atenderse desde
distintas instancias. No requieren una carga manual de documentos.

`kingdom.audience.state-ttl` controla su vigencia; por defecto es `PT10M` (10 minutos).
El usuario de MongoDB necesita permiso para crear el índice TTL de `expiresAt`.
La consulta también comprueba la fecha de vencimiento: no depende de cuándo Mongo
limpie el documento. El callback consume el estado con una eliminación atómica;
un estado vencido, desconocido o ya utilizado nunca autentica ni emite una cookie.

Un callback inválido devuelve HTTP 400 con una página para volver a iniciar el
acceso, sin mostrar el código ni el estado recibidos. Los intentos iniciados antes
de este cambio, que estaban únicamente en memoria, requieren iniciarse de nuevo.

Pruebas de regresión (también ejecutadas antes de publicar en Woodpecker):

```sh
mvn -B -pl kingdom-bastion -am test -Dtest=MongoAudienceStateAdapterTest,AudienceRecoveryTest -Dsurefire.failIfNoSpecifiedTests=false
```

Las pruebas unitarias verifican reemplazo del adaptador usando almacenamiento
compartido simulado, caducidad, uso único y recuperación HTTP sin crear sesión.
No sustituyen una prueba de integración con MongoDB y el proveedor de identidad.
