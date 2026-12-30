#!/usr/bin/env bash
# Runs the "realServer_*" tests against the actual SQL: a throwaway Postgres plus PostgREST
# (the same REST layer Supabase uses). Needs Postgres 14+ and a postgrest binary.
#   POSTGREST=/path/to/postgrest supabase/tests/run.sh
set -euo pipefail
cd "$(dirname "$0")/../.."
PG_BIN=${PG_BIN:-$(ls -d /usr/lib/postgresql/*/bin | tail -1)}
POSTGREST=${POSTGREST:-postgrest}
PGPORT=${PGPORT:-54329}
API_PORT=${API_PORT:-54330}
work=$(mktemp -d)
as_pg() { if [ "$(id -u)" = 0 ]; then runuser -u postgres -- "$@"; else "$@"; fi; }
api_pid=
cleanup() {
    [ -z "$api_pid" ] || kill "$api_pid" 2>/dev/null || true
    as_pg "$PG_BIN/pg_ctl" -D "$work/db" -m immediate stop >/dev/null 2>&1 || true
    rm -rf "$work"
}
trap cleanup EXIT
if [ "$(id -u)" = 0 ]; then chown postgres "$work"; fi
as_pg "$PG_BIN/initdb" -D "$work/db" -U postgres -A trust >/dev/null
as_pg "$PG_BIN/pg_ctl" -D "$work/db" -o "-p $PGPORT -c listen_addresses=127.0.0.1 -k $work" -l "$work/log" -w start >/dev/null
db="postgres://postgres@127.0.0.1:$PGPORT/postgres"
# The roles and default grants a Supabase project starts with.
"$PG_BIN/psql" -q -v ON_ERROR_STOP=1 "$db" <<'SQL'
create role anon nologin;
create role authenticated nologin;
alter default privileges in schema public grant execute on functions to anon, authenticated;
SQL
cat supabase/migrations/*.sql | "$PG_BIN/psql" -q -v ON_ERROR_STOP=1 "$db"

# Nothing but the four functions may be reachable with the public key.
"$PG_BIN/psql" -q -v ON_ERROR_STOP=1 "$db" <<'SQL'
do $$ begin
    assert not has_schema_privilege('anon', 'kalender', 'usage'), 'anon can see the kalender schema';
    assert not has_table_privilege('anon', 'kalender.items', 'select'), 'anon can read items';
    assert not has_table_privilege('anon', 'kalender.calendars', 'select'), 'anon can read calendars';
    assert has_function_privilege('anon', 'public.kg_pull(text,text,bigint)', 'execute'), 'anon cannot pull';
    assert not has_function_privilege('authenticated', 'public.kg_pull(text,text,bigint)', 'execute'), 'unexpected grant';
end $$;
SQL

PGRST_DB_URI="$db" PGRST_DB_SCHEMAS=public PGRST_DB_ANON_ROLE=anon PGRST_SERVER_HOST=127.0.0.1 \
    PGRST_SERVER_PORT=$API_PORT "$POSTGREST" >"$work/api.log" 2>&1 &
api_pid=$!
# Supabase serves PostgREST under /rest/v1.
python3 - "$API_PORT" >"$work/proxy.log" 2>&1 <<'PY' &
import http.client, http.server, sys
port = int(sys.argv[1])
class H(http.server.BaseHTTPRequestHandler):
    def do_POST(self):
        body = self.rfile.read(int(self.headers["Content-Length"]))
        c = http.client.HTTPConnection("127.0.0.1", port)
        c.request("POST", self.path.removeprefix("/rest/v1"), body, {"Content-Type": "application/json"})
        r = c.getresponse(); data = r.read()
        self.send_response(r.status); self.send_header("Content-Length", str(len(data))); self.end_headers()
        if data: self.wfile.write(data)
http.server.ThreadingHTTPServer(("127.0.0.1", port + 1), H).serve_forever()
PY
proxy_pid=$!
trap 'kill $proxy_pid 2>/dev/null || true; cleanup' EXIT
for _ in $(seq 50); do curl -s -o /dev/null "http://127.0.0.1:$API_PORT/" && break; sleep 0.2; done

SHARED_TEST_URL="http://127.0.0.1:$((API_PORT + 1))" \
    ./gradlew :core:test --rerun -PcoreOnly=true --tests '*SharedTest*'
