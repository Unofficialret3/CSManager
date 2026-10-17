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
        "CREATE TABLE contract_row(career_id TEXT NOT NULL REFERENCES career(id) ON DELETE CASCADE, ord INTEGER NOT NULL, contract_id TEXT NOT NULL, kind TEXT NOT NULL, subject TEXT NOT NULL, club TEXT NOT NULL, start_week INTEGER NOT NULL, end_week INTEGER NOT NULL, weekly INTEGER NOT NULL, ended INTEGER NOT NULL, PRIMARY KEY(career_id,ord))",
        "CREATE INDEX contract_by_club ON contract_row(career_id,club,start_week)",
        "CREATE INDEX contract_by_subject ON contract_row(career_id,subject,start_week)",
        "CREATE TABLE retired_player(career_id TEXT NOT NULL REFERENCES career(id) ON DELETE CASCADE, ord INTEGER NOT NULL, player TEXT NOT NULL, week INTEGER NOT NULL, reason TEXT NOT NULL, PRIMARY KEY(career_id,ord))",
        "CREATE INDEX ledger_by_week ON ledger_entry(career_id,club,week)",
        "CREATE INDEX result_by_season ON series_result(career_id,season,seq)",
        "CREATE TABLE market_outcome(career_id TEXT NOT NULL REFERENCES career(id) ON DELETE CASCADE, seq INTEGER NOT NULL, offer_id TEXT NOT NULL, accepted INTEGER NOT NULL, reason TEXT NOT NULL, week INTEGER NOT NULL, PRIMARY KEY(career_id,seq))");
    /** Statements that create schema version 2: the readable match and player history. Every table is written at save time from the career state and only ever appended to. */
    static final List<String> V2=List.of(
        "CREATE TABLE series_history(career_id TEXT NOT NULL REFERENCES career(id) ON DELETE CASCADE, fixture_id TEXT NOT NULL, season INTEGER NOT NULL, week INTEGER NOT NULL, tournament_id TEXT NOT NULL, stage TEXT NOT NULL, best_of INTEGER NOT NULL, club_a TEXT NOT NULL, club_b TEXT NOT NULL, winner TEXT NOT NULL, score_a INTEGER NOT NULL, score_b INTEGER NOT NULL, event_hash TEXT NOT NULL, PRIMARY KEY(career_id,fixture_id))",
        "CREATE INDEX series_by_tournament ON series_history(career_id,tournament_id)",
        "CREATE INDEX series_by_club ON series_history(career_id,club_a,club_b)",
        "CREATE TABLE player_series_stat(career_id TEXT NOT NULL REFERENCES career(id) ON DELETE CASCADE, fixture_id TEXT NOT NULL, player TEXT NOT NULL, club TEXT NOT NULL, rounds INTEGER NOT NULL, kills INTEGER NOT NULL, team_kills INTEGER NOT NULL, deaths INTEGER NOT NULL, assists INTEGER NOT NULL, damage REAL NOT NULL, survived_rounds INTEGER NOT NULL, traded_deaths INTEGER NOT NULL, multi_kills TEXT NOT NULL, clutch_attempts INTEGER NOT NULL, clutch_wins INTEGER NOT NULL, rating REAL, PRIMARY KEY(career_id,fixture_id,player))",
        "CREATE INDEX stat_by_player ON player_series_stat(career_id,player,fixture_id)",
        "CREATE TABLE tournament_history(career_id TEXT NOT NULL REFERENCES career(id) ON DELETE CASCADE, tournament_id TEXT NOT NULL, season INTEGER NOT NULL, kind TEXT NOT NULL, tier INTEGER NOT NULL, start_week INTEGER NOT NULL, end_week INTEGER NOT NULL, champion TEXT NOT NULL, PRIMARY KEY(career_id,tournament_id))",
        "CREATE TABLE tournament_placement(career_id TEXT NOT NULL REFERENCES career(id) ON DELETE CASCADE, tournament_id TEXT NOT NULL, club TEXT NOT NULL, placement TEXT NOT NULL, prize_cents INTEGER NOT NULL, PRIMARY KEY(career_id,tournament_id,club))",
        "CREATE INDEX placement_by_club ON tournament_placement(career_id,club,tournament_id)",
        "CREATE TABLE trophy_history(career_id TEXT NOT NULL REFERENCES career(id) ON DELETE CASCADE, tournament_id TEXT NOT NULL, player TEXT NOT NULL, season INTEGER NOT NULL, points INTEGER NOT NULL, PRIMARY KEY(career_id,tournament_id,player))",
        "CREATE INDEX trophy_by_player ON trophy_history(career_id,player)");
}
