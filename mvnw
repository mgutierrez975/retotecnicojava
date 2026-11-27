#!/bin/sh
set -eu
case "$0" in
    */*) script_dir=${0%/*} ;;
    *) script_dir=. ;;
esac
project_dir=$(CDPATH= cd -- "$script_dir" && pwd)
if [ -n "${JAVA_HOME:-}" ]; then
    java_command="$JAVA_HOME/bin/java"
else
    java_command=java
fi
exec "$java_command" "-Dmaven.multiModuleProjectDirectory=$project_dir" -classpath "$project_dir/.mvn/wrapper/maven-wrapper.jar" org.apache.maven.wrapper.MavenWrapperMain "$@"
