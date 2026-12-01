# Fluxo de desenvolvimento

1. Alterações em branch de trabalho, testes e revisão.
2. CI **Update** deve passar antes de integrar.
3. Quando o Android existir, incluir testes unitários, lint e build de APK.
4. Testar no Edge 20 e depois no E20; documentar diferenças de RAM/ABI.
5. Publicar apenas APK assinado via Eleanor-ota. Nunca substituir um APK já anunciado nem reutilizar versionCode.
6. Modelos e firmware terão manifestos próprios quando definidos. Não misturar com a atualização APK.

O workflow atual valida apenas a infraestrutura. Não simula build de aplicativo. Nenhuma proteção administrativa de branch é pressuposta.
