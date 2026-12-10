# JuanResolve Plus

Plugin de Kino que abre la puerta `juanresolve` para los plugins de JuanResolve
(Kinora y GnulaONE). Plan completo: `PLAN-ULTRA.md`, sección 2 y 4.

## Qué hace

- `proto_juanresolve_resolve({ ref, lang, … })` responde:
  - `{ source: "plus", url, headers }` cuando el Worker ya tiene una URL en su caché.
  - `{ source: "plus", protocol: "juanresolveultra", ref }` cuando no; Kino lo entrega a la app Ultra.
- `proto_juanresolve_status()` responde `{ configured, contributor, mode }`.
- Pantalla propia: estado de la conexión, interruptor "Ayudar a la comunidad" y botón "Instalar Ultra".
- `setupStatus()` / `setupRun()` para que Kinora pueda configurarlo con `kino.plugins.setup`.

## Protección

La lista de quién puede usar la puerta **no vive aquí**: la entrega el Worker firmada
(`/v1/policy`). Sin política verificada se usa un cupo de prueba de 50 llamadas al día.
El archivo público no lleva secretos.

## Desarrollar

```
node sdk/validate.mjs .
node sdk/run.mjs . screen
node sdk/run.mjs . proto juanresolve.resolve '{"ref":"movie:550","lang":"es-MX"}'
```

Firma (después de cualquier cambio en `plugin.js` o en la versión):

```
node sdk/seal.mjs --sign --repo juanresolve/kino-plugin-juanresolve-plus --key <clave>
```

La firma se hace con la clave del autor de Kinora (`AF3C-9D3A-3048-7A14`).
