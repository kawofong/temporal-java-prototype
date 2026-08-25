#!/usr/bin/env bash
# Provisions the environment for the example application: registers the custom search attribute
# and creates the Nexus endpoint (idempotent). Namespace setup uses `temporal operator` for a
# local dev server (--target local) and `temporal cloud` for a Temporal Cloud namespace
# (--target cloud). Safe to re-run.
#
# When you scaffold a new domain, add its search attributes to SEARCH_ATTRIBUTES and its Nexus
# endpoints to create_nexus_endpoints below.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

# Config — override via environment variables when targeting a non-local setup.
# NAMESPACE is the namespace the search attributes and endpoints are provisioned on; it defaults
# to the connection namespace (TEMPORAL_NAMESPACE) so Cloud runs target the Cloud namespace.
NAMESPACE="${NEXUS_NAMESPACE:-${TEMPORAL_NAMESPACE:-default}}"
# API key used by the `temporal cloud` control-plane commands (--target cloud).
API_KEY="${TEMPORAL_API_KEY:-}"
# Prefix applied to account-scoped resource names (Nexus endpoints) so deployments sharing a
# Temporal Cloud account don't collide. Must match ResourcePrefix.DEFAULT on the Java side; the app
# reads the same RESOURCE_PREFIX env var, so both agree.
RESOURCE_PREFIX="${RESOURCE_PREFIX:-temporal-java-prototype}"

# Which command family the setup uses: 'local' -> temporal operator (dev server),
# 'cloud' -> temporal cloud (control plane, authenticated with API_KEY).
TARGET="local"

# Prints usage.
usage() {
    cat <<'EOF'
Usage: demo-setup.sh [--target local|cloud]

  --target local          Provision the namespace with `temporal operator` against a local dev
                          server (default).
  --target cloud          Provision the namespace with `temporal cloud` against a Temporal Cloud
                          namespace (uses TEMPORAL_NAMESPACE/TEMPORAL_API_KEY).
  -h, --help              Show this help.
EOF
}

# Checks whether an exact quoted JSON token appears in a list command's output. Matching the
# quoted token finds the name whether the CLI returns it as an object key or a field value,
# without depending on the exact JSON schema (which differs between operator and cloud).
json_has_token() {
    local token="$1" json="$2"
    grep -q "\"${token}\"" <<<"${json}"
}

# Lists existing Nexus endpoints as JSON, for the existence check. Uses `temporal operator`
# locally and `temporal cloud` for Temporal Cloud. `|| true` so a failed list (e.g. server
# unreachable) yields empty output rather than aborting under `set -e`; the create then surfaces
# the real error.
list_nexus_endpoints_json() {
    if [[ "${TARGET}" == "cloud" ]]; then
        temporal cloud nexus endpoint list --api-key "${API_KEY}" -o json 2>/dev/null || true
    else
        temporal operator nexus endpoint list -o json --tls=false 2>/dev/null || true
    fi
}

# Creates one Nexus endpoint (name, target task queue, description file) that routes a
# cross-domain call, skipping it if it is already present in $4 (the endpoint list JSON). Uses
# `temporal operator` locally and `temporal cloud` for Temporal Cloud (where the endpoint must
# also allow the caller namespace).
create_nexus_endpoint() {
    local name="$1" task_queue="$2" description_file="$3" existing_json="$4"
    echo "==> Nexus endpoint '${name}' -> ${NAMESPACE}/${task_queue}"
    if json_has_token "${name}" "${existing_json}"; then
        echo "    already exists — skipping."
        return 0
    fi
    local output
    if [[ "${TARGET}" == "cloud" ]]; then
        # --allow-namespace grants the caller (same namespace, where the example workflow runs)
        # permission to invoke the endpoint.
        # --idempotent is a safety net alongside the existence check above.
        if output=$(temporal cloud nexus endpoint create \
            --name "${name}" \
            --target-namespace "${NAMESPACE}" \
            --target-task-queue "${task_queue}" \
            --description-file "${description_file}" \
            --allow-namespace "${NAMESPACE}" \
            --idempotent \
            --auto-confirm \
            --api-key "${API_KEY}" 2>&1); then
            echo "    created."
        else
            echo "    failed to create Nexus endpoint:" >&2
            echo "${output}" >&2
            return 1
        fi
    else
        # --tls=false: the local dev server is always plaintext (the CLI otherwise defaults
        # to TLS and fails the handshake).
        if output=$(temporal operator nexus endpoint create \
            --name "${name}" \
            --target-namespace "${NAMESPACE}" \
            --target-task-queue "${task_queue}" \
            --description-file "${description_file}" \
            --tls=false 2>&1); then
            echo "    created."
        else
            echo "    failed to create Nexus endpoint:" >&2
            echo "${output}" >&2
            return 1
        fi
    fi
}

# Creates every Nexus endpoint the example relies on. Each domain that exposes a Nexus service
# gets one endpoint routing callers to its task queue. The endpoint list is fetched once and
# passed to each create so existing endpoints are skipped.
create_nexus_endpoints() {
    local existing_json
    existing_json="$(list_nexus_endpoints_json)"
    create_nexus_endpoint "${RESOURCE_PREFIX}-payment-ep" "payment-task-queue" \
        "${SCRIPT_DIR}/nexus-payment-ep.md" "${existing_json}"
}

# The custom Keyword search attributes the workflows upsert. They must be registered on the
# namespace or workflows that upsert them hang. The local dev server registers these via the
# temporal:dev mise task; Cloud namespaces need them created here.
SEARCH_ATTRIBUTES=(travelerId tripStatus destination ruleStatus)

# Lists existing custom search attributes as JSON, for the existence check. Uses `temporal
# operator` locally and `temporal cloud` for Temporal Cloud. `|| true` as above.
list_search_attributes_json() {
    if [[ "${TARGET}" == "cloud" ]]; then
        temporal cloud namespace search-attribute list \
            --namespace "${NAMESPACE}" --api-key "${API_KEY}" -o json 2>/dev/null || true
    else
        temporal operator search-attribute list \
            --namespace "${NAMESPACE}" -o json --tls=false 2>/dev/null || true
    fi
}

# Registers each search attribute, skipping any already present on the namespace. Uses `temporal
# operator` locally and `temporal cloud` for Temporal Cloud. The list is fetched once up front.
register_search_attributes() {
    local sa output existing_json
    existing_json="$(list_search_attributes_json)"
    for sa in "${SEARCH_ATTRIBUTES[@]}"; do
        echo "==> Search attribute '${sa}' (Keyword) on ${NAMESPACE}"
        if json_has_token "${sa}" "${existing_json}"; then
            echo "    already exists — skipping."
            continue
        fi
        if [[ "${TARGET}" == "cloud" ]]; then
            # --idempotent is a safety net alongside the existence check above.
            if output=$(temporal cloud namespace search-attribute create \
                --namespace "${NAMESPACE}" \
                --name "${sa}" \
                --type Keyword \
                --idempotent \
                --api-key "${API_KEY}" 2>&1); then
                echo "    registered."
            else
                echo "    failed to register search attribute:" >&2
                echo "${output}" >&2
                return 1
            fi
        else
            # --tls=false: the local dev server is always plaintext (the CLI otherwise defaults
            # to TLS and fails the handshake).
            if output=$(temporal operator search-attribute create \
                --namespace "${NAMESPACE}" \
                --name "${sa}" \
                --type Keyword \
                --tls=false 2>&1); then
                echo "    registered."
            else
                echo "    failed to register search attribute:" >&2
                echo "${output}" >&2
                return 1
            fi
        fi
    done
}

# Parse the --target flag.
while [[ $# -gt 0 ]]; do
    case "$1" in
        --target)
            shift
            [[ $# -gt 0 ]] || { echo "Error: --target requires a value (local|cloud)." >&2; exit 1; }
            case "$1" in
                local|cloud) TARGET="$1" ;;
                *) echo "Error: --target must be 'local' or 'cloud', got '$1'." >&2; exit 1 ;;
            esac
            ;;
        -h|--help)
            usage
            exit 0
            ;;
        *)
            echo "Error: unknown option '$1'." >&2
            usage >&2
            exit 1
            ;;
    esac
    shift
done

# The `temporal cloud` commands need credentials; fail early with a clear message rather than a
# confusing CLI error if .env.cloud is missing or half-filled.
if [[ "${TARGET}" == "cloud" ]]; then
    [[ -n "${API_KEY}" ]] || { echo "Error: --target cloud requires TEMPORAL_API_KEY." >&2; exit 1; }
    [[ -n "${NAMESPACE}" ]] || { echo "Error: --target cloud requires TEMPORAL_NAMESPACE." >&2; exit 1; }
fi

register_search_attributes
create_nexus_endpoints
echo "==> Environment ready."
