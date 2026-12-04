package com.example.data

/**
 * Level 1-25 tables for every building (part 56), generated from the milestone rows by /tmp/gen56/gen_kt.py.
 * Same numbers as cf_bld_row / cf_lvl_value on the server. Upgrading TO level L costs row L.
 */
object BuildingCurves {
    class Row(val food: LongArray, val stone: LongArray, val gold: LongArray, val secs: LongArray, val power: LongArray)

    private val rows: Map<String, Row> = mapOf(
        "CASTLE" to Row(longArrayOf(0L, 1200L, 2960L, 7300L, 18000L, 27900L, 43100L, 66800L, 103000L, 160000L, 223000L, 312000L, 436000L, 609000L, 850000L, 1150000L, 1550000L, 2090000L, 2820000L, 3800000L, 5070000L, 6750000L, 9000000L, 12000000L, 16000000L),
            longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 18100L, 24500L, 33200L, 45000L, 66600L, 98600L, 146000L, 216000L, 320000L, 442000L, 609000L, 840000L, 1160000L, 1600000L, 2180000L, 2970000L, 4040000L, 5510000L, 7500000L),
            longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 43600L, 44300L, 45000L, 66600L, 98600L, 146000L, 216000L, 320000L, 452000L, 639000L, 902000L, 1270000L, 1800000L),
            longArrayOf(0L, 45L, 113L, 286L, 720L, 1111L, 1714L, 2646L, 4083L, 6300L, 8642L, 11855L, 16262L, 22307L, 30600L, 38268L, 47857L, 59849L, 74845L, 93600L, 114749L, 140676L, 172461L, 211428L, 259200L),
            longArrayOf(200L, 346L, 600L, 1040L, 1800L, 2460L, 3350L, 4570L, 6230L, 8500L, 10800L, 13700L, 17400L, 22100L, 28000L, 34700L, 43000L, 53400L, 66100L, 82000L, 100000L, 123000L, 150000L, 184000L, 225000L)),
        "MILITARY" to Row(longArrayOf(800L, 1470L, 2680L, 4910L, 9000L, 14100L, 22100L, 34600L, 54200L, 85000L, 119000L, 166000L, 231000L, 322000L, 450000L, 606000L, 817000L, 1100000L, 1480000L, 2000000L, 2650000L, 3520000L, 4660000L, 6180000L, 8200000L),
            longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 5720L, 8960L, 14000L, 22000L, 32700L, 48700L, 72400L, 108000L, 160000L, 221000L, 305000L, 420000L, 580000L, 800000L, 1090000L, 1490000L, 2040000L, 2780000L, 3800000L),
            longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 10300L, 14300L, 20000L, 29900L, 44800L, 67000L, 100000L, 150000L, 212000L, 300000L, 425000L, 601000L, 850000L),
            longArrayOf(25L, 49L, 95L, 185L, 360L, 550L, 841L, 1285L, 1963L, 3000L, 4156L, 5756L, 7974L, 11045L, 15300L, 19134L, 23928L, 29924L, 37423L, 46800L, 57374L, 70338L, 86231L, 105714L, 129600L),
            longArrayOf(90L, 153L, 260L, 441L, 750L, 1030L, 1400L, 1920L, 2630L, 3600L, 4580L, 5830L, 7410L, 9430L, 12000L, 14900L, 18400L, 22800L, 28300L, 35000L, 42700L, 52200L, 63700L, 77800L, 95000L)),
        "PLOT" to Row(longArrayOf(300L, 554L, 1020L, 1890L, 3500L, 5450L, 8480L, 13200L, 20600L, 32000L, 44900L, 63100L, 88700L, 125000L, 175000L, 236000L, 318000L, 429000L, 578000L, 780000L, 1030000L, 1370000L, 1820000L, 2410000L, 3200000L),
            longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 2120L, 3300L, 5140L, 8000L, 12000L, 17900L, 26800L, 40100L, 60000L, 83300L, 116000L, 161000L, 223000L, 310000L, 419000L, 567000L, 766000L, 1040000L, 1400000L),
            longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 4050L, 5700L, 8000L, 11800L, 17300L, 25400L, 37400L, 55000L, 78200L, 111000L, 158000L, 225000L, 320000L),
            longArrayOf(15L, 28L, 52L, 97L, 180L, 268L, 399L, 595L, 886L, 1320L, 1821L, 2513L, 3467L, 4784L, 6600L, 8222L, 10242L, 12759L, 15894L, 19800L, 24200L, 29577L, 36150L, 44182L, 54000L),
            longArrayOf(40L, 67L, 113L, 190L, 320L, 436L, 594L, 809L, 1100L, 1500L, 1910L, 2430L, 3090L, 3930L, 5000L, 6190L, 7650L, 9470L, 11700L, 14500L, 17600L, 21300L, 25800L, 31300L, 38000L)),
        "WALL" to Row(longArrayOf(0L, 840L, 2070L, 5110L, 12600L, 19500L, 30200L, 46800L, 72100L, 112000L, 156000L, 218000L, 305000L, 426000L, 595000L, 805000L, 1080000L, 1460000L, 1970000L, 2660000L, 3550000L, 4720000L, 6300000L, 8400000L, 11200000L),
            longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 12700L, 17200L, 23200L, 31500L, 46600L, 69000L, 102000L, 151000L, 224000L, 309000L, 426000L, 588000L, 812000L, 1120000L, 1530000L, 2080000L, 2830000L, 3860000L, 5250000L),
            longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 30500L, 31000L, 31500L, 46600L, 69000L, 102000L, 151000L, 224000L, 316000L, 447000L, 631000L, 889000L, 1260000L),
            longArrayOf(0L, 34L, 85L, 214L, 540L, 833L, 1286L, 1984L, 3062L, 4725L, 6482L, 8891L, 12196L, 16730L, 22950L, 28701L, 35893L, 44887L, 56134L, 70200L, 86062L, 105507L, 129346L, 158571L, 194400L),
            longArrayOf(140L, 242L, 420L, 728L, 1260L, 1720L, 2340L, 3200L, 4360L, 5950L, 7560L, 9590L, 12200L, 15500L, 19600L, 24300L, 30100L, 37400L, 46300L, 57400L, 70000L, 86100L, 105000L, 129000L, 158000L)),
        "ACADEMY" to Row(longArrayOf(0L, 780L, 1920L, 4740L, 11700L, 18100L, 28000L, 43400L, 67000L, 104000L, 145000L, 203000L, 283000L, 396000L, 552000L, 748000L, 1010000L, 1360000L, 1830000L, 2470000L, 3300000L, 4390000L, 5850000L, 7800000L, 10400000L),
            longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 11800L, 15900L, 21600L, 29200L, 43300L, 64100L, 94900L, 140000L, 208000L, 287000L, 396000L, 546000L, 754000L, 1040000L, 1420000L, 1930000L, 2630000L, 3580000L, 4880000L),
            longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 28300L, 28800L, 29200L, 43300L, 64100L, 94900L, 140000L, 208000L, 294000L, 415000L, 586000L, 826000L, 1170000L),
            longArrayOf(0L, 31L, 79L, 200L, 504L, 778L, 1200L, 1852L, 2858L, 4410L, 6049L, 8298L, 11383L, 15615L, 21420L, 26788L, 33500L, 41894L, 52392L, 65520L, 80324L, 98473L, 120723L, 148000L, 181440L),
            longArrayOf(130L, 225L, 390L, 676L, 1170L, 1600L, 2180L, 2970L, 4050L, 5520L, 7020L, 8900L, 11300L, 14400L, 18200L, 22600L, 28000L, 34700L, 43000L, 53300L, 65000L, 80000L, 97500L, 120000L, 146000L)),
        "STOREHOUSE" to Row(longArrayOf(0L, 540L, 1330L, 3280L, 8100L, 12600L, 19400L, 30100L, 46400L, 72000L, 100000L, 140000L, 196000L, 274000L, 382000L, 518000L, 698000L, 940000L, 1270000L, 1710000L, 2280000L, 3040000L, 4050000L, 5400000L, 7200000L),
            longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 8140L, 11000L, 14900L, 20200L, 30000L, 44400L, 65700L, 97200L, 144000L, 199000L, 274000L, 378000L, 522000L, 720000L, 981000L, 1340000L, 1820000L, 2480000L, 3380000L),
            longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 19600L, 19900L, 20200L, 30000L, 44400L, 65700L, 97200L, 144000L, 203000L, 288000L, 406000L, 572000L, 810000L),
            longArrayOf(0L, 22L, 56L, 143L, 360L, 556L, 857L, 1323L, 2042L, 3150L, 4321L, 5928L, 8131L, 11154L, 15300L, 19134L, 23928L, 29924L, 37422L, 46800L, 57374L, 70338L, 86230L, 105714L, 129600L),
            longArrayOf(90L, 156L, 270L, 468L, 810L, 1110L, 1510L, 2060L, 2800L, 3820L, 4860L, 6160L, 7830L, 9940L, 12600L, 15600L, 19400L, 24000L, 29700L, 36900L, 45000L, 55400L, 67500L, 82800L, 101000L)),
        "WATCHTOWER" to Row(longArrayOf(0L, 540L, 1330L, 3280L, 8100L, 12600L, 19400L, 30100L, 46400L, 72000L, 100000L, 140000L, 196000L, 274000L, 382000L, 518000L, 698000L, 940000L, 1270000L, 1710000L, 2280000L, 3040000L, 4050000L, 5400000L, 7200000L),
            longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 8140L, 11000L, 14900L, 20200L, 30000L, 44400L, 65700L, 97200L, 144000L, 199000L, 274000L, 378000L, 522000L, 720000L, 981000L, 1340000L, 1820000L, 2480000L, 3380000L),
            longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 19600L, 19900L, 20200L, 30000L, 44400L, 65700L, 97200L, 144000L, 203000L, 288000L, 406000L, 572000L, 810000L),
            longArrayOf(0L, 22L, 56L, 143L, 360L, 556L, 857L, 1323L, 2042L, 3150L, 4321L, 5928L, 8131L, 11154L, 15300L, 19134L, 23928L, 29924L, 37422L, 46800L, 57374L, 70338L, 86230L, 105714L, 129600L),
            longArrayOf(90L, 156L, 270L, 468L, 810L, 1110L, 1510L, 2060L, 2800L, 3820L, 4860L, 6160L, 7830L, 9940L, 12600L, 15600L, 19400L, 24000L, 29700L, 36900L, 45000L, 55400L, 67500L, 82800L, 101000L))
    )

    private val values: Map<String, LongArray> = mapOf(
        "march_base" to longArrayOf(5000L, 6020L, 7250L, 8720L, 10500L, 11900L, 13600L, 15500L, 17600L, 20000L, 22500L, 25300L, 28500L, 32000L, 36000L, 39300L, 43000L, 46900L, 51300L, 56000L, 60300L, 64900L, 69900L, 75200L, 81000L),
        "wall_hp" to longArrayOf(2000L, 2990L, 4470L, 6690L, 10000L, 12600L, 15900L, 20100L, 25400L, 32000L, 38900L, 47300L, 57500L, 69900L, 85000L, 102000L, 122000L, 146000L, 175000L, 210000L, 250000L, 297000L, 353000L, 420000L, 500000L),
        "trap_cap" to longArrayOf(500L, 748L, 1120L, 1670L, 2500L, 3110L, 3880L, 4830L, 6020L, 7500L, 8730L, 10200L, 11800L, 13800L, 16000L, 17900L, 20000L, 22400L, 25000L, 28000L, 30800L, 33900L, 37200L, 40900L, 45000L),
        "batch_cap" to longArrayOf(50L, 70L, 90L, 110L, 150L, 180L, 210L, 250L, 300L, 350L, 400L, 460L, 530L, 610L, 700L, 790L, 880L, 990L, 1110L, 1250L, 1370L, 1510L, 1660L, 1820L, 2000L),
        "ward_cap" to longArrayOf(1500L, 1900L, 2400L, 3100L, 4000L, 4800L, 5700L, 6700L, 8000L, 9500L, 10800L, 12300L, 13900L, 15800L, 18000L, 19900L, 22100L, 24500L, 27100L, 30000L, 32500L, 35300L, 38300L, 41500L, 45000L),
        "rally_cap" to longArrayOf(25000L, 30000L, 35000L, 42000L, 50000L, 57000L, 66000L, 76000L, 87000L, 100000L, 112000L, 125000L, 140000L, 156000L, 175000L, 192000L, 210000L, 230000L, 251000L, 275000L, 296000L, 319000L, 344000L, 371000L, 400000L),
        "reinforce_cap" to longArrayOf(10000L, 12500L, 16000L, 20000L, 25000L, 29500L, 34500L, 40000L, 47000L, 55000L, 61500L, 68500L, 76500L, 85000L, 95000L, 103500L, 112500L, 122500L, 133000L, 145000L, 154500L, 165000L, 176000L, 187500L, 200000L),
        "helps" to longArrayOf(10L, 11L, 12L, 12L, 13L, 14L, 15L, 16L, 17L, 18L, 18L, 19L, 20L, 21L, 22L, 22L, 23L, 24L, 25L, 26L, 27L, 28L, 28L, 29L, 30L),
        "vault_fw" to longArrayOf(50000L, 58900L, 69300L, 81500L, 96000L, 113000L, 133000L, 156000L, 184000L, 217000L, 255000L, 300000L, 354000L, 416000L, 490000L, 577000L, 679000L, 799000L, 940000L, 1110000L, 1300000L, 1530000L, 1800000L, 2120000L, 2500000L),
        "vault_stone" to longArrayOf(20000L, 23500L, 27700L, 32600L, 38400L, 45200L, 53200L, 62600L, 73700L, 86700L, 102000L, 120000L, 141000L, 166000L, 196000L, 231000L, 271000L, 319000L, 376000L, 443000L, 521000L, 613000L, 722000L, 850000L, 1000000L),
        "vault_gold" to longArrayOf(5000L, 5890L, 6930L, 8150L, 9600L, 11300L, 13300L, 15600L, 18400L, 21700L, 25500L, 30000L, 35400L, 41600L, 49000L, 57700L, 67900L, 79900L, 94000L, 111000L, 130000L, 153000L, 180000L, 212000L, 250000L),
        "plot_out" to longArrayOf(600L, 830L, 1150L, 1590L, 2200L, 2730L, 3390L, 4210L, 5230L, 6500L, 7680L, 9080L, 10700L, 12700L, 15000L, 17500L, 20300L, 23600L, 27500L, 32000L, 36900L, 42500L, 49000L, 56400L, 65000L),
        "hero_slots" to longArrayOf(1L, 1L, 1L, 1L, 1L, 1L, 1L, 1L, 1L, 2L, 2L, 2L, 2L, 2L, 2L, 2L, 2L, 2L, 2L, 3L, 3L, 3L, 3L, 3L, 3L)
    )

    fun family(type: BuildingType): String = when (type) {
        BuildingType.KEEP -> "CASTLE"
        BuildingType.WALL -> "WALL"
        BuildingType.ACADEMY -> "ACADEMY"
        BuildingType.STOREHOUSE -> "STOREHOUSE"
        BuildingType.WATCHTOWER -> "WATCHTOWER"
        BuildingType.FARM, BuildingType.LUMBER, BuildingType.QUARRY, BuildingType.MINT -> "PLOT"
        else -> "MILITARY"
    }

    private fun i(level: Long) = (level.coerceIn(1L, 25L) - 1).toInt()

    fun cost(type: BuildingType, level: Long): ResourceCost {
        val r = rows.getValue(family(type)); val k = i(level)
        return ResourceCost(food = r.food[k], timber = r.food[k], stone = r.stone[k], gold = r.gold[k])
    }

    fun baseSecs(type: BuildingType, level: Long): Long = rows.getValue(family(type)).secs[i(level)]

    fun power(type: BuildingType, level: Long): Long = PowerSpec.building(type, level)   // part 62: Castle curve x weight

    fun value(table: String, level: Long): Long = values.getValue(table)[i(level)]

    /** Castle level a building opens at: Quarry 5, Gold Mine 12. */
    fun unlockCastle(type: BuildingType): Long = when (type) {
        BuildingType.QUARRY -> 5L
        BuildingType.SANCTUM -> 6L   // part 135
        BuildingType.MINT -> 12L
        else -> 1L
    }

    /** What Castle level [level] needs: the Wall one below, plus the milestone buildings one below. */
    fun castlePrereqs(level: Long): Map<BuildingType, Long> {
        if (level < 2) return emptyMap()
        val m = linkedMapOf(BuildingType.WALL to level - 1)
        when (level) {
            5L -> m[BuildingType.BARRACKS] = 4L
            10L -> { m[BuildingType.ACADEMY] = 9L; m[BuildingType.STABLES] = 9L }
            15L -> { m[BuildingType.ACADEMY] = 14L; m[BuildingType.ARCHERY] = 14L; m[BuildingType.EMBASSY] = 14L }
            20L -> { m[BuildingType.ACADEMY] = 19L; m[BuildingType.MAGE_SPIRE] = 19L; m[BuildingType.HOSPITAL] = 19L }
            25L -> { m[BuildingType.ACADEMY] = 24L; m[BuildingType.ALLIANCE_HALL] = 24L; m[BuildingType.SIEGE] = 24L }
        }
        return m
    }

    fun castleMissing(e: PlayerEmpire, level: Long): List<Pair<BuildingType, Long>> =
        castlePrereqs(level).filter { (b, need) -> e.buildingLevel(b) < need }.toList()

    /** Free finish: 5 minutes, plus VIP minutes. */
    const val FREE_FINISH_SECS = 300L

    fun maxHelps(embassyLevel: Long): Long = value("helps", embassyLevel)
    fun heroSlots(castleLevel: Long): Long = value("hero_slots", castleLevel)
    fun marchBase(castleLevel: Long): Long = value("march_base", castleLevel)
    fun rallyBase(hallLevel: Long): Long = value("rally_cap", hallLevel)
    fun reinforceBase(embassyLevel: Long): Long = value("reinforce_cap", embassyLevel)
    fun wardCap(level: Long): Long = value("ward_cap", level)
    fun trapCap(wallLevel: Long): Long = value("trap_cap", wallLevel)
    fun wallHp(wallLevel: Long): Long = value("wall_hp", wallLevel)
    fun batchCap(hallLevel: Long): Long = value("batch_cap", hallLevel)

    /** Storehouse protection per resource. */
    fun vault(level: Long, resource: ResourceType): Long = when (resource) {
        ResourceType.STONE -> value("vault_stone", level)
        ResourceType.GOLD -> value("vault_gold", level)
        else -> value("vault_fw", level)
    }

    /** Per-hour output of one plot: Farm & Sawmill full, Quarry 0.45x, Gold Mine 0.12x. */
    fun plotOutput(resource: ResourceType, level: Long): Long {
        val base = value("plot_out", level).toDouble()
        return Math.round(base * when (resource) {
            ResourceType.FOOD, ResourceType.TIMBER -> 1.0
            ResourceType.STONE -> 0.45
            ResourceType.GOLD -> 0.12
        })
    }
}
