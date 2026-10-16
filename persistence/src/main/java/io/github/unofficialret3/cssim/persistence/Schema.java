package io.github.unofficialret3.cssim.persistence;
import java.util.List;
/** The versioned DDL of the savegame file. Version 1 is the first and only released layout; every later change is a new migration. */
final class Schema {
    /** Statics only. */
    private Schema() { }
    /** Statements that create schema version 1: career identity, hot snapshots and append-only history, all keyed by career. */
    static final List<String> V1=List.of(
        "CREATE TABLE career(id TEXT PRIMARY KEY, seed INTEGER NOT NULL, schema_version INTEGER NOT NULL, content_fingerprint TEXT NOT NULL, rules_hash TEXT NOT NULL, created_utc TEXT NOT NULL)",
        "CREATE TABLE snapshot(career_id TEXT NOT NULL REFERENCES career(id) ON DELETE CASCADE, revision INTEGER NOT NULL, kind TEXT NOT NULL, payload TEXT NOT NULL, sha256 TEXT NOT NULL, PRIMARY KEY(career_id,revision))",
        "CREATE TABLE ledger_entry(career_id TEXT NOT NULL REFERENCES career(id) ON DELETE CASCADE, club TEXT NOT NULL, entry_id TEXT NOT NULL, seq INTEGER NOT NULL, week INTEGER NOT NULL, kind TEXT NOT NULL, amount INTEGER NOT NULL, payload TEXT NOT NULL, PRIMARY KEY(career_id,club,entry_id))",
        "CREATE TABLE series_result(career_id TEXT NOT NULL REFERENCES career(id) ON DELETE CASCADE, fixture_id TEXT NOT NULL, seq INTEGER NOT NULL, season INTEGER NOT NULL, winner TEXT NOT NULL, event_hash TEXT NOT NULL, payload TEXT NOT NULL, sha256 TEXT NOT NULL, PRIMARY KEY(career_id,fixture_id))",
        "CREATE TABLE ranking_history(career_id TEXT NOT NULL REFERENCES career(id) ON DELETE CASCADE, seq INTEGER NOT NULL, fixture_id TEXT NOT NULL, payload TEXT NOT NULL, PRIMARY KEY(career_id,seq))",
        "CREATE TABLE development_report(career_id TEXT NOT NULL REFERENCES career(id) ON DELETE CASCADE, week INTEGER NOT NULL, input_digest TEXT NOT NULL, payload TEXT NOT NULL, sha256 TEXT NOT NULL, PRIMARY KEY(career_id,week))",
        "CREATE TABLE command_journal(career_id TEXT NOT NULL REFERENCES career(id) ON DELETE CASCADE, scope TEXT NOT NULL, seq INTEGER NOT NULL, command_id TEXT NOT NULL, payload TEXT NOT NULL, PRIMARY KEY(career_id,scope,seq))",
        "CREATE TABLE season_archive(career_id TEXT NOT NULL REFERENCES career(id) ON DELETE CASCADE, season_index INTEGER NOT NULL, summary_sha256 TEXT NOT NULL, payload TEXT NOT NULL, PRIMARY KEY(career_id,season_index))",
        "CREATE TABLE market_outcome(career_id TEXT NOT NULL REFERENCES career(id) ON DELETE CASCADE, seq INTEGER NOT NULL, offer_id TEXT NOT NULL, accepted INTEGER NOT NULL, reason TEXT NOT NULL, week INTEGER NOT NULL, PRIMARY KEY(career_id,seq))");
}
