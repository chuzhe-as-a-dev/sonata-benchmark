#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd -- "${SCRIPT_DIR}/../.." && pwd)"
SONATA_IMAGE="sonata-server:cluster"
SEATA_IMAGE="sonata-seata:cluster"
ARTIFACT_DIR="${SCRIPT_DIR}/.artifacts"
# The config digest identifies an image under both the classic and the containerd image store
CONFIG_DIGEST='{{with index . "Descriptor"}}{{index .annotations "config.digest"}}{{else}}{{.Id}}{{end}}'

BUILD_CONTEXT="$(mktemp -d -t sonata-build-context.XXXXXX)"
trap 'rm -rf -- "${BUILD_CONTEXT}"' EXIT

"${REPO_ROOT}/scripts/build-seata.sh"
(cd -- "${REPO_ROOT}" && ./mvnw -B -q -DskipTests clean package)

cp "${REPO_ROOT}"/target/sonata-server-*.jar "${BUILD_CONTEXT}/sonata-server.jar"
cp "${REPO_ROOT}/src/main/resources/scalar-tpcc-schema.json" "${BUILD_CONTEXT}/"
tar -xzf "${REPO_ROOT}"/dependency/seata/distribution/target/apache-seata-*-incubating-bin.tar.gz \
    -C "${BUILD_CONTEXT}" --strip-components=1 --wildcards '*/seata-server/'

docker build --provenance=false --file "${SCRIPT_DIR}/docker/sonata-server.Dockerfile" --tag "${SONATA_IMAGE}" "${BUILD_CONTEXT}"
docker build --provenance=false --file "${SCRIPT_DIR}/docker/sonata-seata.Dockerfile" --tag "${SEATA_IMAGE}" "${BUILD_CONTEXT}"

# Saves an image unless its archive already holds the same image, as recorded in <archive>.digest
export_image() {
    local image="$1"
    local archive="${ARTIFACT_DIR}/$2"
    local digest
    digest="$(docker image inspect --format "${CONFIG_DIGEST}" "${image}")"
    if [[ "$(cat "${archive}.digest" 2>/dev/null)" == "${digest}" ]]; then
        echo "Reused ${archive}"
        return
    fi
    rm -f -- "${archive}.digest"
    docker save "${image}" | gzip >"${archive}"
    echo "${digest}" >"${archive}.digest"
    echo "Wrote ${archive}"
}

mkdir -p -- "${ARTIFACT_DIR}"
export_image "${SONATA_IMAGE}" sonata-server.tar.gz
export_image "${SEATA_IMAGE}" sonata-seata.tar.gz
