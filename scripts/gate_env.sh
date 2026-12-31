# Sourced by scripts/gates.sh and both git hooks.
# On a Mac, pin Gradle to a full JDK 21 (with jmods): the IDE's bundled JBR lacks them and breaks JdkImageTransform.
# CI keeps the JDK its workflow sets up.
if [ -z "${CI:-}" ] && JAVA_HOME_21=$(/usr/libexec/java_home -v 21 2>/dev/null); then
    export JAVA_HOME="$JAVA_HOME_21"
fi
