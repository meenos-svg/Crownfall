"""
Lord talent trees (part 133): the one source for supabase/133_talent_trees.sql (node table)
and app/src/main/java/com/example/data/TalentTreeData.kt. Run: python3 tools/talents/tree.py

Each node: id, tree, kind, row (0-8), col (0-4), name, max rank, prerequisites, how they combine
(ALL or ANY), exclusive sibling, stats per rank {stat: value}, cooldown / duration seconds (actives),
and the codex text. Stats in UNWIRED are shown but do nothing yet (a later update wires them).
"""
import json, os

W, E, B = "WARFARE", "ECONOMY", "BALANCE"
P, OFF, ECO, SUP = "PASSIVE", "OFFENSIVE_ACTIVE", "ECONOMIC_ACTIVE", "SUPPORT_ACTIVE"
INF = ["infantry", "pikemen"]   # pikemen fight as infantry for talents

def per(total, ranks): return round(total / ranks, 6)

def n(id, tree, kind, row, col, name, max_rank, parents=(), any_parent=False, excl=None, stats=None, cd=None, dur=None, text=""):
    return dict(id=id, tree=tree, kind=kind, row=row, col=col, name=name, max=max_rank,
                parents=[{"id": p, "rank": r} for p, r in parents], any=any_parent, excl=excl,
                stats=stats or {}, cd=cd, dur=dur, text=text)

def cls(stat, classes, v): return {f"{stat}_{c}": v for c in classes}

NODES = [
    # ---------------------------------------------------------------- WARFARE (14 passives + 4 actives)
    n("PAS_W01", W, P, 0, 2, "March Capacity I", 5, stats={"march_cap": 500}, text="+500 troops per march per rank."),
    n("ACT_W01", W, OFF, 1, 2, "Immediate Return", 1, [("PAS_W01", 3)], cd=8 * 3600,
      text="Recalls every march on the Realm map (not rallies) in 3 seconds."),
    n("PAS_W02", W, P, 2, 1, "Vanguard Might", 5, [("ACT_W01", 1)],
      stats={**cls("atk", INF + ["cavalry"], 1.6)}, text="+1.6% Infantry and Cavalry ATK per rank."),
    n("PAS_W03", W, P, 2, 3, "Backline Fury", 5, [("ACT_W01", 1)],
      stats={**cls("atk", ["archers", "mages", "siege"], 1.6)}, text="+1.6% Ranged, Mage and Siege ATK per rank."),
    n("PAS_W04", W, P, 3, 0, "Infantry Bastion", 10, [("PAS_W02", 3)],
      stats={**cls("def", INF, 1.5), **cls("hp", INF, 1.5)}, text="+1.5% Infantry DEF and HP per rank."),
    n("PAS_W05", W, P, 3, 1, "Cavalry Charge", 10, [("PAS_W02", 3)],
      stats={"atk_cavalry": 1.5, "flank": 0.5}, text="+1.5% Cavalry ATK and +0.5% flank damage (rounds 1-3) per rank."),
    n("PAS_W06", W, P, 3, 2, "Arcane Conduit", 10, [("PAS_W03", 3)],
      stats={"atk_mages": 1.5, "pierce_mages": 0.8}, text="+1.5% Mage ATK and +0.8% Mage defense penetration per rank."),
    n("PAS_W07", W, P, 3, 3, "Marksman Focus", 10, [("PAS_W03", 3)],
      stats={"atk_archers": 1.5, "dealt_archers": 0.5}, text="+1.5% Ranged ATK and +0.5% Ranged damage dealt per rank."),
    n("PAS_W08", W, P, 3, 4, "Siege Demolition", 10, [("PAS_W03", 3)],
      stats={"siege_vs_walls": 2.0}, text="+2% Siege ATK against walls and wall traps per rank."),
    n("ACT_W02", W, OFF, 4, 2, "Total Mobilization", 1, [("PAS_W04", 5), ("PAS_W05", 5), ("PAS_W06", 5), ("PAS_W07", 5), ("PAS_W08", 5)],
      any_parent=True, cd=12 * 3600, dur=3600, text="+10% march capacity for 1 hour."),
    n("PAS_W09", W, P, 5, 1, "Shieldwall Mastery", 15, [("ACT_W02", 1)],
      stats={**cls("hp", INF + ["cavalry"], 1.2)}, text="+1.2% Infantry and Cavalry HP per rank."),
    n("PAS_W10", W, P, 5, 3, "Eldritch Ward", 15, [("ACT_W02", 1)],
      stats={**cls("def", ["mages", "archers"], 1.2), **cls("hp", ["mages", "archers"], 1.2)},
      text="+1.2% Mage and Ranged DEF and HP per rank."),
    n("PAS_W11", W, P, 6, 1, "Thunderous Hooves", 15, [("PAS_W09", 10)],
      stats={"atk_cavalry": per(22, 15), "march_speed": per(10, 15)}, text="Up to +22% Cavalry ATK and +10% march speed."),
    n("PAS_W12", W, P, 6, 2, "Spellweaver's Ruin", 15, [("PAS_W10", 10)],
      stats={"atk_mages": per(22, 15), "dealt_mages": per(5, 15)}, text="Up to +22% Mage ATK and +5% Mage cleave damage."),
    n("PAS_W13", W, P, 6, 3, "Lethal Volley", 15, [("PAS_W10", 10)],
      stats={"atk_archers": per(22, 15), "atk_siege": per(10, 15)}, text="Up to +22% Ranged ATK and +10% Siege ATK."),
    n("PAS_W14", W, P, 7, 2, "All-Troop Lethality", 20, [("PAS_W11", 10), ("PAS_W12", 10), ("PAS_W13", 10)], any_parent=True,
      stats={"atk_all": 0.6, "hp_all": 0.4}, text="+0.6% ATK and +0.4% HP for all troops per rank."),
    n("ACT_W03A", W, OFF, 8, 1, "Rescue", 1, [("PAS_W14", 15)], excl="ACT_W03B", cd=24 * 3600,
      text="Your next solo attack on a lord sends all your dead troops to the hospital instead (up to its room)."),
    n("ACT_W03B", W, OFF, 8, 3, "Arcane Cataclysm", 1, [("PAS_W14", 15)], excl="ACT_W03A", cd=24 * 3600,
      text="Your next attack deals +15% damage with all troops and +15% Mage defense penetration."),
    # ---------------------------------------------------------------- ECONOMY (8 passives + 3 actives)
    n("PAS_E01", E, P, 0, 2, "Construction Speed I", 5, stats={"build_speed": 2.0}, text="+2% construction speed per rank."),
    n("ACT_E01", E, ECO, 1, 2, "Bumper Harvest", 1, [("PAS_E01", 3)], cd=12 * 3600,
      text="Instantly collect 5 hours of your city's Food, Wood, Stone and Gold output."),
    n("PAS_E02", E, P, 2, 2, "Academy Scholar I", 10, [("ACT_E01", 1)], stats={"research_speed": 1.2}, text="+1.2% research speed per rank."),
    n("PAS_E03", E, P, 3, 1, "Timber & Harvest", 10, [("PAS_E02", 5)],
      stats={"yield_food": 2.5, "yield_timber": 2.5}, text="+2.5% Food and Wood output from your plots per rank."),
    n("PAS_E04", E, P, 3, 3, "Masonry & Minting", 10, [("PAS_E02", 5)],
      stats={"yield_stone": 2.5, "yield_gold": 2.5}, text="+2.5% Stone and Gold output from your plots per rank."),
    n("ACT_E02", E, ECO, 4, 2, "Crazy Gathering", 1, [("PAS_E03", 5), ("PAS_E04", 5)], any_parent=True, cd=24 * 3600, dur=2 * 3600,
      text="+100% gathering speed on the Realm map for 2 hours."),
    n("PAS_E05", E, P, 5, 2, "Caravan Load Capacity", 15, [("ACT_E02", 1)], stats={"load": 2.0}, text="+2% troop load per rank."),
    n("PAS_E06", E, P, 6, 1, "Construction Speed II", 15, [("PAS_E05", 10)], stats={"build_speed": 1.2}, text="+1.2% construction speed per rank."),
    n("PAS_E07", E, P, 6, 3, "Academy Scholar II", 15, [("PAS_E05", 10)], stats={"research_speed": 1.2}, text="+1.2% research speed per rank."),
    n("PAS_E08", E, P, 7, 2, "Master Gatherer", 20, [("PAS_E06", 10), ("PAS_E07", 10)], any_parent=True,
      stats={"gather_speed": 1.75}, text="+1.75% gathering speed for every resource per rank."),
    n("ACT_E03", E, ECO, 8, 2, "Instant Gather", 1, [("PAS_E08", 15)], cd=24 * 3600,
      text="Your gathering marches finish at once, filled up to their load, and head home."),
    # ---------------------------------------------------------------- BALANCE (7 passives + 3 actives)
    n("PAS_B01", B, P, 0, 2, "Stamina Recovery I", 5, stats={"stamina_regen": 3.0}, text="+3% stamina recovery per rank."),
    n("ACT_B01", B, SUP, 1, 2, "Energetic Surge", 1, [("PAS_B01", 3)], cd=12 * 3600, text="+50 stamina at once (can go over the cap, up to 200)."),
    n("PAS_B02", B, P, 2, 2, "Monster Slayer March", 10, [("ACT_B01", 1)],
      stats={"monster_march_speed": 2.5, "pve_dmg": 1.0}, text="+2.5% march speed to monsters and bosses and +1% damage to them per rank."),
    n("PAS_B03", B, P, 3, 2, "Sanctum & Conscription", 10, [("PAS_B02", 5)], stats={"train_speed": 1.5}, text="+1.5% training speed per rank."),
    n("ACT_B02", B, SUP, 4, 2, "Trap & Mana Surge", 1, [("PAS_B03", 5)], cd=18 * 3600, dur=3600,
      text="500 free wall traps of your best kind, and +20% training speed for 1 hour."),
    n("PAS_B04", B, P, 5, 2, "Expanded Infirmary", 15, [("ACT_B02", 1)],
      stats={"beds_flat": per(20000, 15), "heal_cost": per(-15, 15)}, text="Up to +20,000 hospital beds and -15% healing cost."),
    n("PAS_B05", B, P, 6, 1, "Bastion Engineer", 15, [("PAS_B04", 10)],
      stats={"trap_atk": per(25, 15), "trap_build_speed": per(25, 15)}, text="Up to +25% wall trap ATK and +25% trap building speed."),
    n("PAS_B06", B, P, 6, 3, "Garrison Arcane Watch", 15, [("PAS_B04", 10)],
      stats={"garrison_def": 1.2}, text="+1.2% DEF for all troops defending your castle per rank."),
    n("PAS_B07", B, P, 7, 2, "Field Medic", 20, [("PAS_B05", 10), ("PAS_B06", 10)], any_parent=True,
      stats={"heal_speed": 1.75}, text="+1.75% healing speed per rank."),
    n("ACT_B03", B, SUP, 8, 2, "Sovereign's Sanctuary", 1, [("PAS_B07", 15)], cd=24 * 3600, dur=2 * 3600,
      text="+100% storehouse protection and +20% Mage and wall trap damage when defending, for 2 hours."),
]

# Stats with no server hook yet: shown, marked "arrives in a later update".
UNWIRED = {"siege_vs_walls", "load", "stamina_regen", "monster_march_speed", "pve_dmg", "heal_cost",
           "trap_build_speed", "garrison_def", "heal_speed"}

def check():
    ids = {x["id"] for x in NODES}
    assert len(ids) == len(NODES)
    for x in NODES:
        assert 0 <= x["row"] <= 8 and 0 <= x["col"] <= 4
        for p in x["parents"]:
            assert p["id"] in ids, p
            par = next(y for y in NODES if y["id"] == p["id"])
            assert p["rank"] <= par["max"] and par["row"] < x["row"], (x["id"], p)
        if x["excl"]: assert x["excl"] in ids
        assert (x["kind"] == P) == (x["cd"] is None), x["id"]

def kt():
    def s(v): return json.dumps(v)
    out = ["package com.example.data", "", "// Generated by tools/talents/tree.py (part 133). Do not edit by hand.", "",
           "internal val TALENT_NODES: List<TalentNodeDef> = listOf("]
    for x in NODES:
        parents = ", ".join(f'{s(p["id"])} to {p["rank"]}' for p in x["parents"])
        stats = ", ".join(f'{s(k)} to {float(v)!r}' for k, v in x["stats"].items())
        parents = f"listOf({parents})" if parents else "emptyList()"
        stats = f"mapOf({stats})" if stats else "emptyMap()"
        out.append(f'    TalentNodeDef({s(x["id"])}, TalentTreeTab.{x["tree"]}, LordSkillType.{x["kind"]}, {x["row"]}, {float(x["col"])}f, '
                   f'{s(x["name"])}, {x["max"]}, {parents}, {"true" if x["any"] else "false"}, '
                   f'{s(x["excl"]) if x["excl"] else "null"}, {stats}, '
                   f'{str(x["cd"]) + "L" if x["cd"] else "null"}, {str(x["dur"]) + "L" if x["dur"] else "null"}, {s(x["text"])}),')
    out.append(")")
    out.append("")
    out.append("internal val TALENT_UNWIRED: Set<String> = setOf(" + ", ".join(s(u) for u in sorted(UNWIRED)) + ")")
    return "\n".join(out) + "\n"

def sql_rows():
    def q(v): return "'" + str(v).replace("'", "''") + "'"
    rows = []
    for x in NODES:
        rows.append("  (" + ", ".join([
            q(x["id"]), q(x["tree"]), q(x["kind"]), str(x["row"]), str(float(x["col"])), q(x["name"]), str(x["max"]),
            q(json.dumps(x["parents"])) + "::jsonb", "true" if x["any"] else "false",
            q(x["excl"]) if x["excl"] else "NULL", q(json.dumps(x["stats"])) + "::jsonb",
            str(x["cd"]) if x["cd"] else "NULL", str(x["dur"]) if x["dur"] else "NULL", q(x["text"])]) + ")")
    return ",\n".join(rows)

if __name__ == "__main__":
    check()
    root = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    open(os.path.join(root, "app/src/main/java/com/example/data/TalentTreeData.kt"), "w").write(kt())
    open(os.path.join(root, "tools/talents/nodes.sql.inc"), "w").write(sql_rows() + "\n")
    for t in (W, E, B):
        ns = [x for x in NODES if x["tree"] == t]
        print(t, len(ns), "nodes,", sum(x["max"] for x in ns if not x["excl"] or x["id"].endswith("A")), "points to max")
