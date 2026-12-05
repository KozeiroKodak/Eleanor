# Checkpoint de recuperacao MTP-051

Branch de referencia: backup/main-847eb12-051 (a partir de main 847eb121206dadf4f6ac79524e3f31e4662df7eb).

## Referencias preservadas

- Eleanor main: 847eb121206dadf4f6ac79524e3f31e4662df7eb.
- Eleanor-ota main (conteudo publicado): e230f0590ad4b88b78557159e5a3e45d505a8731. Branch de referencia: backup/legacy-r23-051 nesse mesmo commit.
- modules/signed.json publicado: blob 78faa96cafd04bd9331fb0a46583cafcfe6b06ec (revisao 23).
- modules/content.json publicado (Eleanor-ota): blob 7ced65c83244fa28e8d20ac44dc93bb6dd292feb (revisao 23).
- manifest.json do canal alpha (Eleanor-ota): blob 8e05dda3aff84f8d95c94c81332b0e28976facd4.
- APK atual (sem recompilacao): versionName 0.1.34-alpha, versionCode 36, source_sha 1c09bde97cb5af35ebf9ba5155500e0aee3349fa, sha256 444aa0477c048e61eb47a0c5bff48c1afa5eb921a68c7d9bd54abb4afbee8912, tamanho 136922927 bytes, certificate_sha256 cd2d0e5e5583a364d34d5450bfa86a4bd954a5a9122604c1876005b81cb13a36, url https://github.com/KozeiroKodak/Eleanor-ota/releases/download/v0.1.34-alpha/eleanor.apk.

## Rollback modular monotonico

modules/rollback/content-r25-rollback-of-r23.json: conteudo da r23 publicada com revisao 25 e versoes incrementadas (brain 8, integrations 10). Nao reduz nenhuma versao, atende validateUpgrade e restaura o conteudo r23 se a r24 causar regressao. Usar apenas apos a r24 ter sido publicada; se a r24 nao foi publicada, a r25 nao e necessaria.

## Observacoes

- Nao foi possivel baixar o APK para hashear localmente: o sandbox nao tem rede. Os valores acima sao os publicados no manifesto, que devem ser conferidos contra o asset da release v0.1.34-alpha por quem tiver acesso ao download.
- Os hashes sao referencias do manifesto, nao verificacao independente do arquivo.
