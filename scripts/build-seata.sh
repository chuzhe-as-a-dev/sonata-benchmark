#!/usr/bin/env bash
set -euo pipefail

SEATA_SOURCE_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../dependency/seata" && pwd)"

# The TC's dependency copy only adds and overwrites jars, so a dependency upgrade would leave the old version behind
rm -rf -- "${SEATA_SOURCE_DIR}/server/target/lib"

cd -- "${SEATA_SOURCE_DIR}"
./mvnw \
    -B \
    -Dcheckstyle.skip=true \
    -Djacoco.skip=true \
    -Dmaven.test.skip=true \
    -Dpmd.skip=true \
    -Dsource.skip=true \
    -Dspotless.skip=true \
    -P release-seata \
    -pl all,seata-spring-boot-starter,distribution \
    -am \
    install
