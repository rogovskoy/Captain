#!/bin/sh
# Подключает компьютер к Captain по USB
adb wait-for-device && adb forward tcp:8080 tcp:8080 && echo "Открывайте http://127.0.0.1:8080"
