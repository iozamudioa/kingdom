# Vida y muerte de una tavern

El registro es por `instanceId`: una baja elimina esa instancia, nunca las demás
réplicas ni la definición del catálogo.

- `POST /internal/kingdom/taverns` renueva `lastSeenAt`. Una instancia solamente
  entra en las rutas si su destino responde.
- `DELETE /internal/kingdom/taverns/{instanceId}` elimina el registro persistido
  y retira su ruta de memoria. Es idempotente y requiere el mismo rol `TAVERN`
  y autenticación interna que el registro. Las credenciales actuales son compartidas
  por los emissaries; no representan identidad individual por instancia.
- El emissary Java envía la baja en `@PreDestroy`, detiene los heartbeats y limita
  el tiempo de sus llamadas HTTP. Las aplicaciones deben incorporar el snapshot
  actualizado para recibir ese comportamiento.
- Cada 15 segundos Bastion revisa las instancias recientes contra el catálogo y
  su endpoint de salud. Dos fallos consecutivos retiran una instancia activa;
  una respuesta posterior permite recuperarla. Un destino que nunca respondió
  no se activa al arrancar. Los estados 4xx prueban conectividad (algunas health
  requieren autenticación); 5xx, DNS, conexión y timeout se consideran fallos.
- Los registros sin heartbeat durante dos horas quedan fuera de la restauración
  y de la validación de registros nuevos, incluso después de reiniciar Bastion.
  No se borran documentos históricos automáticamente. El intervalo admite los
  emissaries existentes que renuevan cada hora.
- Una revisión iniciada antes de un alta o una baja descarta sus resultados para
  no resucitar una instancia eliminada ni retirar una recién registrada.
- Entre réplicas con la misma ruta se prefiere el `startedAt` más reciente; la
  ruta más específica conserva prioridad. No se implementa reintento automático
  de peticiones de negocio, para evitar duplicar escrituras.

Configuración: `kingdom.registry.lease=PT2H` y
`kingdom.registry.refresh-ms=15000`. La lease debe superar el intervalo de
registro más un margen de fallos. Un apagado abrupto (`SIGKILL`, host caído) no
puede avisar: la comprobación de salud cubre ese caso, con una ventana de detección.

El cliente HTTP del gateway y el de salud limitan la caché DNS positiva a cinco
segundos y no cachean respuestas DNS negativas. Esto permite resolver la nueva
IP de Docker al recrear contenedores sin reiniciar Bastion. No corrige nombres
ausentes de la red Docker ni direcciones IP literales obsoletas.
