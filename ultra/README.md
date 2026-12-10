# JuanResolve Ultra

App Android (Kotlin) que Kino enlaza como resolutor externo con el protocolo
`juanresolveultra`. Plan completo: `PLAN-ULTRA.md`, sección 5.

## Qué incluye

- Servicio AIDL `IExternalResolver` (`resolve`, `cancel`) con el `intent-filter`
  `com.arkiv.player.action.RESOLVE_EXTERNAL` y el meta `RESOLVER_PROTOCOLS`.
- `PolicyStore`: baja `/v1/policy`, verifica la firma Ed25519 y decide a qué app atiende
  (paquete + certificado). Sin política válida no atiende a nadie.
- `RefVerifier`: solo acepta refs con la forma que entrega el Worker.
- `LoopbackServer`: GET y HEAD con `Range`, token secreto en la ruta.
- `ContribService`: registro y consulta de jobs en primer plano. Los providers pesados
  **todavía no están portados**, así que no reclama jobs.
- Onboarding mínimo: "Ayudar a la comunidad", permiso de batería y Terminar.

## Compilar

El APK se compila en GitHub Actions (`.github/workflows/build.yml`) con
`gradle :app:assembleDebug`. Descarga el artefacto `juanresolve-ultra-debug`.
Un tag `v*` compila el release y lo publica.

Sin keystore configurado, el release se firma con la clave de depuración. Para que
`PolicyStore` reconozca a Kino, añade en `PUBLIC_KEYS` la clave pública del Worker
y pon el certificado de Kino en la política (`apps`).

## Lo que falta

- Portar los providers de scraping (§5.4).
- Devolver `onResult` con la URL o con el loopback (§5.5).
- Reclamar jobs de contribución cuando existan providers.
