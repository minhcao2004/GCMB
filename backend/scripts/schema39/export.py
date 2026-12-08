"""Export the isolated schema39 database and its compatibility map."""

import argparse
import json
import os
from pathlib import Path
import subprocess
import tempfile


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--postgres-bin", type=Path, default=Path(r"C:/Program Files/PostgreSQL/18/bin"))
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[3]
    definitions = Path(__file__).resolve().parent / "sql"
    artifacts = root / "backend" / "target" / "schema39-lab" / "exports"
    mapping_file = root / "backend" / "target" / "schema39-lab" / "table-map.json"
    environment = {**os.environ, "PGCLIENTENCODING": "UTF8"}
    connection = ["-w", "-h", "127.0.0.1", "-p", "55439", "-U", "gcmb_lab", "-d", "gcmb_schema39"]
    psql = [str(args.postgres_bin / "psql.exe"), "-X", "-qAt", "-v", "ON_ERROR_STOP=1", *connection]
    query = """
    SELECT json_build_object('database',current_database(),'port',inet_server_port(),
      'directory',current_setting('data_directory'),
      'version',(SELECT version FROM public.flyway_schema_history WHERE success ORDER BY installed_rank DESC LIMIT 1),
      'tables',(SELECT count(*) FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace
                WHERE n.nspname='gcmb' AND c.relkind IN ('r','p')));
    """
    source = json.loads(subprocess.check_output(psql, input=query, encoding="utf-8", env=environment))
    if (source["database"] != "gcmb_schema39" or source["port"] != 55439 or source["tables"] != 39
            or source["version"] != "83"
            or not source["directory"].replace("\\", "/").endswith("/schema39-lab/pgdata")):
        raise ValueError("Expected the isolated schema39 V83 database with 39 physical tables")
    mapping = json.loads(mapping_file.read_text(encoding="utf-8"))
    if len(mapping) != 112 or len({item["storage"] for item in mapping.values()}) != 39:
        raise ValueError("Expected the existing 112-to-39 compatibility map")

    definitions.mkdir(parents=True, exist_ok=True)
    artifacts.mkdir(parents=True, exist_ok=True)
    dump = [str(args.postgres_bin / "pg_dump.exe"), *connection, "--no-owner", "--no-privileges", "--no-tablespaces"]
    with tempfile.TemporaryDirectory(prefix="schema39-export-", dir=artifacts) as temporary:
        schema = Path(temporary) / "schema.sql"
        history = Path(temporary) / "history.sql"
        subprocess.run([*dump, "--schema-only", "--file", str(schema)], env=environment, check=True)
        subprocess.run([*dump, "--data-only", "--table=public.flyway_schema_history", "--file", str(history)],
                       env=environment, check=True)
        destination = definitions / "gcmb_schema39_v83.sql"
        destination.write_bytes(
            b"-- GCMB V83 with 39 application tables and 86 views.\n"
            b"-- Includes public.flyway_schema_history and its 81 applied migration records.\n"
            b"-- Import into a new PostgreSQL 18 database using psql.\n"
            b"\\set ON_ERROR_STOP on\nBEGIN;\n"
            + schema.read_bytes() + b"\n" + history.read_bytes() + b"\nCOMMIT;\n"
        )
    (definitions / "table-map.json").write_text(json.dumps(mapping, indent=2) + "\n", encoding="utf-8")

    demo = artifacts / "gcmb_schema39_demo.sql"
    subprocess.run([*dump, "--file", str(demo)], env=environment, check=True)
    print(f"Schema and Flyway history: {destination}")
    print(f"Demo snapshot: {demo}")
    print(f"Compatibility map: {definitions / 'table-map.json'}")


if __name__ == "__main__":
    main()
