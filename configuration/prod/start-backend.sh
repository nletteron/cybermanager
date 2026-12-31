#!/bin/sh
set -eu

if [ "${CM_FLYWAY_LOCATIONS:-}" = "filesystem:$CM_MIGRATION_MOUNT" ]; then
    migrations=/app/db/migration
    if [ -d "$CM_MIGRATION_MOUNT" ]; then
        # Keep local migrations while supplying any new scripts from the image.
        migrations=$(mktemp -d)
        cp -R /app/db/migration/. "$migrations/"
        cp -R "$CM_MIGRATION_MOUNT/." "$migrations/"
    fi
    export CM_FLYWAY_LOCATIONS="filesystem:$migrations"
fi

exec java -jar /app/application.jar "$@"
