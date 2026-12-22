#!/bin/sh

set -eu

if [ "${RENEWED_LINEAGE:-}" = "/etc/letsencrypt/live/thefit.duckdns.org" ]; then
    /usr/bin/docker exec the-fit-frontend nginx -t
    /usr/bin/docker exec the-fit-frontend nginx -s reload
fi