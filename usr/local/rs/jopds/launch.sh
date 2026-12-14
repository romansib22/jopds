#!/bin/sh
# Запуск приложения в foreground — с журналом в стандартный вывод.
# Этот же скрипт запускает systemd (etc/systemd/system/jopds.service) и пишет журнал в файл.
# .env читается из рабочего каталога, поэтому сначала переход в каталог приложения
dir="/usr/local/rs/jopds"
cd "$dir" || exit 1
exec /usr/bin/java \
-server \
-Duser.timezone=GMT -Duser.language=en \
-Xms128m -Xmx2G -Xss1m \
-Dspring.config.additional-location=file:"${dir}"/ \
-jar "${dir}"/jopds.jar
