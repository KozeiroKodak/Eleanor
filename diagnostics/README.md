# Diagnóstico inicial

Com depuração USB autorizada, execute localmente:
```sh
adb shell getprop ro.product.cpu.abilist
adb shell getprop ro.build.version.release
adb shell cat /proc/meminfo
adb shell df -h /data
adb shell cat /proc/swaps
adb shell dumpsys battery
adb shell dumpsys thermalservice
adb shell pm list features
```

Não publicar saída bruta contendo identificadores. Repetir em ambos os celulares. Nenhum comando altera dados.
