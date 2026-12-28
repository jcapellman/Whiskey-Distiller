package com.whiskeydistiller

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlin.random.Random

data class Game(
    val id: Long,
    val distilleryName: String,
    val playerName: String,
    val year: Int,
    val quarter: Int,
    val cash: Double,
    val campaignActive: Boolean,
    val parentId: Long? = null,
    val acquired: Boolean = false,
    val startedTurn: Long = 0,
    val marketSize: Int = 1,
    val rivalProfile: String = "",
)

data class Warehouse(
    val id: Long,
    val name: String,
    val capacity: Int,
    val barrelsStored: Int,
    val condition: Int = 100,
    val safety: Boolean = false,
    val insured: Boolean = false,
)

data class Batch(
    val id: Long,
    val warehouseId: Long,
    val warehouseName: String,
    val name: String,
    val barrels: Int,
    val ageMonths: Int,
    val type: String,
    val baseQuality: Int,
    val productionGrade: ProductionGrade,
    val cask: Cask,
    val yieldFactor: Double = 1.0,
    val recipeId: Long? = null,
    val edition: Int = 1,
) {
    val quality: Int get() = spiritQuality(baseQuality, ageMonths, type, cask)
}

data class GameEvent(val date: String, val description: String)
data class LedgerEntry(val description: String, val amount: Double, val date: String)

class GameDatabase(
    context: Context,
    databaseName: String = "whiskey-distiller.db",
    private val competitionRandom: Random = Random.Default,
    private val businessRandom: Random = Random.Default,
) : SQLiteOpenHelper(context.applicationContext, databaseName, null, 8) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE games (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                distillery_name TEXT NOT NULL,
                player_name TEXT NOT NULL,
                year INTEGER NOT NULL,
                quarter INTEGER NOT NULL,
                cash REAL NOT NULL,
                campaign_active INTEGER NOT NULL DEFAULT 0
            )""",
        )
        db.execSQL(
            """CREATE TABLE warehouses (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                game_id INTEGER NOT NULL,
                name TEXT NOT NULL,
                capacity INTEGER NOT NULL
            )""",
        )
        db.execSQL(
            """CREATE TABLE batches (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                game_id INTEGER NOT NULL,
                warehouse_id INTEGER NOT NULL,
                name TEXT NOT NULL,
                barrels INTEGER NOT NULL,
                age_months INTEGER NOT NULL,
                type TEXT NOT NULL,
                base_quality INTEGER NOT NULL,
                production_grade TEXT NOT NULL,
                cask TEXT NOT NULL
            )""",
        )
        db.execSQL(
            """CREATE TABLE events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                game_id INTEGER NOT NULL,
                date TEXT NOT NULL,
                description TEXT NOT NULL
            )""",
        )
        db.execSQL(
            """CREATE TABLE ledger (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                game_id INTEGER NOT NULL,
                date TEXT NOT NULL,
                description TEXT NOT NULL,
                amount REAL NOT NULL
            )""",
        )
        createReleases(db)
        createBusiness(db)
        expandBusiness(db)
        createRivalProfiles(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE batches ADD COLUMN base_quality INTEGER NOT NULL DEFAULT 40")
            db.execSQL("ALTER TABLE batches ADD COLUMN production_grade TEXT NOT NULL DEFAULT 'STANDARD'")
            db.execSQL("ALTER TABLE batches ADD COLUMN cask TEXT NOT NULL DEFAULT 'FRESH_OAK'")
            createReleases(db)
        }
        if (oldVersion < 3) {
            db.execSQL("UPDATE games SET cash = cash * 100")
            db.execSQL("UPDATE ledger SET amount = amount * 100")
            db.execSQL("UPDATE releases SET price = price * 100, revenue = revenue * 100")
            db.execSQL(
                """INSERT INTO events (game_id, date, description)
                   SELECT id, quarter || '-' || year,
                   'Economy updated: cash, release prices, revenue and ledger amounts were rescaled. Older event descriptions retain their original amounts.'
                   FROM games""",
            )
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE games ADD COLUMN campaign_active INTEGER NOT NULL DEFAULT 0")
            if (oldVersion >= 2) {
                db.execSQL("ALTER TABLE releases ADD COLUMN special INTEGER NOT NULL DEFAULT 0")
            }
        }
        if (oldVersion in 2..4) {
            db.execSQL("ALTER TABLE releases ADD COLUMN award_active INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE releases ADD COLUMN last_competition_turn INTEGER NOT NULL DEFAULT -1")
        }
        if (oldVersion < 6) {
            createBusiness(db)
            db.rawQuery("SELECT id, quality, proof, special, price FROM releases WHERE inventory > 0", null).use { cursor ->
                while (cursor.moveToNext()) {
                    val quality = cursor.getInt(1)
                    val proof = cursor.getInt(2)
                    val special = cursor.getInt(3) != 0
                    val oldSuggested = (600.0 + quality * 22.0) * proof / 100 * if (special) 1.25 else 1.0
                    val price = roundedPrice((cursor.getDouble(4) * suggestedPrice(quality, proof, special) / oldSuggested).coerceIn(100.0, 10_000.0))
                    db.execSQL("UPDATE releases SET price = ? WHERE id = ?", arrayOf<Any>(price, cursor.getLong(0)))
                }
            }
            db.execSQL("""INSERT INTO events (game_id, date, description)
                SELECT id, quarter || '-' || year,
                'Business balance updated: unsold case prices adjusted to the new wholesale scale. Cash, earned revenue and existing assets are preserved.'
                FROM games""")
        }
        if (oldVersion < 7) expandBusiness(db)
        if (oldVersion < 8) createRivalProfiles(db)
    }

    private fun createRivalProfiles(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE games ADD COLUMN rival_profile TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE games ADD COLUMN acquired_by INTEGER")
        db.execSQL("UPDATE games SET acquired_by = parent_id WHERE acquired = 1")
        rivalProfiles.forEach { profile ->
            db.execSQL("UPDATE games SET rival_profile = ? WHERE parent_id IS NOT NULL AND distillery_name IN (?, ?)",
                arrayOf<Any>(profile.key, profile.name, profile.legacyName))
        }
        db.execSQL("UPDATE games SET rival_profile = 'regional' WHERE parent_id IS NOT NULL AND rival_profile = ''")
    }

    private fun expandBusiness(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE games ADD COLUMN market_size INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE games ADD COLUMN world_expanded INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE business ADD COLUMN negative_quarters INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE business ADD COLUMN outcome TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE releases ADD COLUMN peak_popularity REAL NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE releases ADD COLUMN inherited_popularity REAL NOT NULL DEFAULT 0")
    }

    private fun createBusiness(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE games ADD COLUMN parent_id INTEGER")
        db.execSQL("ALTER TABLE games ADD COLUMN acquired INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE games ADD COLUMN started_turn INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE games SET started_turn = year * 4 + quarter")
        db.execSQL("ALTER TABLE warehouses ADD COLUMN condition INTEGER NOT NULL DEFAULT 100")
        db.execSQL("ALTER TABLE warehouses ADD COLUMN safety INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE warehouses ADD COLUMN insured INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE batches ADD COLUMN yield_factor REAL NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE batches ADD COLUMN recipe_id INTEGER")
        db.execSQL("ALTER TABLE batches ADD COLUMN edition INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE releases ADD COLUMN recipe_id INTEGER")
        db.execSQL("ALTER TABLE releases ADD COLUMN edition INTEGER NOT NULL DEFAULT 1")
        db.execSQL("""CREATE TABLE business (
            game_id INTEGER PRIMARY KEY, cooldown INTEGER NOT NULL DEFAULT 0,
            demand_quarters INTEGER NOT NULL DEFAULT 0, demand_type TEXT NOT NULL DEFAULT 'WHISKEY',
            cost_quarters INTEGER NOT NULL DEFAULT 0, weather_quarters INTEGER NOT NULL DEFAULT 0,
            debt REAL NOT NULL DEFAULT 0
        )""")
        db.execSQL("""CREATE TABLE recipes (
            id INTEGER PRIMARY KEY AUTOINCREMENT, game_id INTEGER NOT NULL, name TEXT NOT NULL,
            type TEXT NOT NULL, grade TEXT NOT NULL, cask TEXT NOT NULL,
            target_age INTEGER NOT NULL, proof INTEGER NOT NULL, next_edition INTEGER NOT NULL DEFAULT 2
        )""")
    }

    private fun createReleases(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE releases (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                game_id INTEGER NOT NULL,
                name TEXT NOT NULL,
                type TEXT NOT NULL,
                quality INTEGER NOT NULL,
                proof INTEGER NOT NULL,
                inventory INTEGER NOT NULL,
                price REAL NOT NULL,
                revenue REAL NOT NULL DEFAULT 0,
                special INTEGER NOT NULL DEFAULT 0,
                award_active INTEGER NOT NULL DEFAULT 0,
                last_competition_turn INTEGER NOT NULL DEFAULT -1
            )""",
        )
    }

    fun createGame(distilleryName: String, playerName: String): Long {
        val now = java.util.Calendar.getInstance()
        return writableDatabase.insertOrThrow(
            "games",
            null,
            ContentValues().apply {
                put("distillery_name", distilleryName)
                put("player_name", playerName)
                put("year", now.get(java.util.Calendar.YEAR))
                put("quarter", 1)
                put("cash", STARTING_CASH)
                put("started_turn", now.get(java.util.Calendar.YEAR).toLong() * 4 + 1)
            },
        )
    }

    fun games(): List<Game> = readableDatabase.rawQuery(
        "SELECT * FROM games WHERE parent_id IS NULL ORDER BY year DESC, quarter DESC, id DESC",
        null,
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(cursor.toGame())
        }
    }

    fun game(id: Long): Game? = readableDatabase.query(
        "games",
        null,
        "id = ?",
        arrayOf(id.toString()),
        null,
        null,
        null,
    ).use { cursor -> if (cursor.moveToFirst()) cursor.toGame() else null }

    fun warehouses(gameId: Long): List<Warehouse> = readableDatabase.rawQuery(
        """SELECT w.id, w.name, w.capacity, COALESCE(SUM(b.barrels), 0), w.condition, w.safety, w.insured
           FROM warehouses w LEFT JOIN batches b ON b.warehouse_id = w.id
           WHERE w.game_id = ? GROUP BY w.id ORDER BY w.name COLLATE NOCASE""",
        arrayOf(gameId.toString()),
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(Warehouse(cursor.getLong(0), cursor.getString(1), cursor.getInt(2), cursor.getInt(3),
                    cursor.getInt(4), cursor.getInt(5) != 0, cursor.getInt(6) != 0))
            }
        }
    }

    fun addWarehouse(gameId: Long, name: String, capacity: Int) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val current = game(gameId) ?: error("Saved game was not found")
            require(name.isNotBlank() && capacity in listOf(50, 100, 1_000, 5_000, 10_000)) { "Choose a warehouse name and supported capacity." }
            val cost = warehouseCost(capacity)
            require(current.cash >= cost) { "Not enough cash to build this warehouse." }
            db.insertOrThrow(
                "warehouses",
                null,
                ContentValues().apply {
                    put("game_id", gameId)
                    put("name", name)
                    put("capacity", capacity)
                },
            )
            db.execSQL("UPDATE games SET cash = cash - ? WHERE id = ?", arrayOf<Any>(cost, gameId))
            recordTransaction(db, current, "Built $name", -cost)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun batches(gameId: Long): List<Batch> = readableDatabase.rawQuery(
        """SELECT b.id, b.warehouse_id, w.name, b.name, b.barrels, b.age_months, b.type,
                  b.base_quality, b.production_grade, b.cask, b.yield_factor, b.recipe_id, b.edition
           FROM batches b JOIN warehouses w ON w.id = b.warehouse_id
           WHERE b.game_id = ? ORDER BY b.name COLLATE NOCASE""",
        arrayOf(gameId.toString()),
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(
                    Batch(
                        cursor.getLong(0),
                        cursor.getLong(1),
                        cursor.getString(2),
                        cursor.getString(3),
                        cursor.getInt(4),
                        cursor.getInt(5),
                        cursor.getString(6),
                        cursor.getInt(7),
                        ProductionGrade.valueOf(cursor.getString(8)),
                        Cask.valueOf(cursor.getString(9)),
                        cursor.getDouble(10),
                        if (cursor.isNull(11)) null else cursor.getLong(11),
                        cursor.getInt(12),
                    ),
                )
            }
        }
    }

    fun addBatch(
        gameId: Long,
        warehouseId: Long,
        name: String,
        barrels: Int,
        type: String,
        grade: ProductionGrade = ProductionGrade.STANDARD,
        cask: Cask = Cask.FRESH_OAK,
        recipeId: Long? = null,
    ) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val current = game(gameId) ?: error("Saved game $gameId was not found")
            val warehouse = warehouses(gameId).firstOrNull { it.id == warehouseId }
                ?: error("Warehouse $warehouseId was not found")
            require(name.isNotBlank() && barrels > 0 && barrels <= warehouse.capacity - warehouse.barrelsStored) {
                "The batch exceeds the remaining warehouse capacity or has an invalid name."
            }
            require(type in spiritTypes) { "Choose a supported spirit type." }
            require(warehouse.condition > 20) { "Repair this warehouse before starting production." }
            val recipe = recipeId?.let { id -> recipes(gameId).firstOrNull { it.id == id } ?: error("Recipe was not found.") }
            require(recipe == null || (recipe.grade == grade && recipe.cask == cask && recipe.type == type)) { "The edition must use its lineage recipe." }
            val cost = barrels * grade.cost * businessState(gameId).productionFactor
            require(current.cash >= cost) { "Not enough cash to produce this batch." }
            db.insertOrThrow(
                "batches",
                null,
                ContentValues().apply {
                    put("game_id", gameId)
                    put("warehouse_id", warehouseId)
                    put("name", name)
                    put("barrels", barrels)
                    put("age_months", 0)
                    put("type", type)
                    put("base_quality", grade.quality + Random.nextInt(-5, 6))
                    put("production_grade", grade.name)
                    put("cask", cask.name)
                    recipe?.let {
                        put("recipe_id", it.id)
                        put("edition", it.nextEdition)
                    }
                },
            )
            recipe?.let { db.execSQL("UPDATE recipes SET next_edition = next_edition + 1 WHERE id = ?", arrayOf(it.id)) }
            db.execSQL("UPDATE games SET cash = cash - ? WHERE id = ?", arrayOf<Any>(cost, gameId))
            recordTransaction(db, current, "Produced $name", -cost)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun releaseBatch(gameId: Long, batchId: Long, proof: Int = 100, price: Double? = null, special: Boolean = false) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val current = game(gameId) ?: error("Saved game $gameId was not found")
            val batch = batches(gameId).firstOrNull { it.id == batchId }
                ?: error("Batch $batchId was not found")
            val inventory = maturedYield(batch.barrels, proof, batch.ageMonths, batch.type, batch.yieldFactor)
            require(inventory > 0) { "No full cases remain. Retire this depleted batch." }
            val quality = bottledQuality(batch.quality, batch.ageMonths, proof)
            val specialCost = if (special) batch.barrels * SPECIAL_RELEASE_COST_PER_BARREL else 0.0
            require(!special || specialReleaseEligible(batch.ageMonths, quality)) {
                "Special releases require at least $SPECIAL_RELEASE_MIN_MONTHS months and $SPECIAL_RELEASE_MIN_QUALITY quality."
            }
            require(current.cash >= specialCost || !special) { "Not enough cash for a special release." }
            val requestedPrice = price ?: suggestedPrice(quality, proof, special)
            require(requestedPrice.isFinite() && requestedPrice in 100.0..10_000.0) { "Case price must be between $100 and $10,000." }
            val casePrice = roundedPrice(requestedPrice)
            val predecessor = batch.recipeId?.let { id ->
                releases(gameId).filter { it.recipeId == id && it.edition < batch.edition }.maxByOrNull { it.edition }
            }
            val inherited = if (predecessor != null && quality >= predecessor.quality)
                maxOf(predecessor.peakPopularity, predecessor.inheritedPopularity) * (1 + (quality - predecessor.quality) * 0.01)
            else 0.0
            val recipeId = batch.recipeId ?: db.insertOrThrow("recipes", null, ContentValues().apply {
                put("game_id", gameId)
                put("name", batch.name)
                put("type", batch.type)
                put("grade", batch.productionGrade.name)
                put("cask", batch.cask.name)
                put("target_age", batch.ageMonths)
                put("proof", proof)
            })
            db.insertOrThrow("releases", null, ContentValues().apply {
                put("game_id", gameId)
                put("name", batch.name)
                put("type", batch.type)
                put("quality", quality)
                put("proof", proof)
                put("inventory", inventory)
                put("price", casePrice)
                put("special", if (special) 1 else 0)
                put("recipe_id", recipeId)
                put("edition", batch.edition)
                put("inherited_popularity", inherited)
            })
            check(db.delete("batches", "id = ? AND game_id = ?", arrayOf(batchId.toString(), gameId.toString())) == 1)
            if (special) {
                db.execSQL("UPDATE games SET cash = cash - ? WHERE id = ?", arrayOf<Any>(specialCost, gameId))
                recordTransaction(db, current, "Special release: ${batch.name}", -specialCost)
            }
            db.insertOrThrow("events", null, ContentValues().apply {
                put("game_id", gameId)
                put("date", "${current.quarter}-${current.year}")
                put("description", "Bottled ${batch.name}${if (special) " as a special release" else ""}: $inventory cases, quality $quality/100, $proof proof. Sales begin next quarter.")
            })
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun releases(gameId: Long): List<BottledRelease> = readableDatabase.rawQuery(
        """SELECT id, name, type, quality, proof, inventory, price, revenue, special,
                  award_active, last_competition_turn, recipe_id, edition, peak_popularity, inherited_popularity FROM releases WHERE game_id = ? ORDER BY id""",
        arrayOf(gameId.toString()),
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(
                BottledRelease(cursor.getLong(0), cursor.getString(1), cursor.getString(2), cursor.getInt(3),
                    cursor.getInt(4), cursor.getInt(5), cursor.getDouble(6), cursor.getDouble(7),
                    cursor.getInt(8) != 0, cursor.getInt(9) != 0, cursor.getLong(10),
                    if (cursor.isNull(11)) null else cursor.getLong(11), cursor.getInt(12), cursor.getDouble(13), cursor.getDouble(14)),
            )
        }
    }

    fun priceRelease(gameId: Long, releaseId: Long, price: Double) {
        require(price.isFinite() && price in 100.0..10_000.0) { "Case price must be between $100 and $10,000." }
        check(writableDatabase.update("releases", ContentValues().apply { put("price", roundedPrice(price)) },
            "id = ? AND game_id = ?", arrayOf(releaseId.toString(), gameId.toString())) == 1) {
            "Release $releaseId was not found."
        }
    }

    fun startCampaign(gameId: Long) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val current = game(gameId) ?: error("Saved game $gameId was not found")
            require(!current.campaignActive) { "A campaign is already scheduled for next quarter." }
            require(current.cash >= CAMPAIGN_COST) { "Not enough cash for a marketing campaign." }
            require(releases(gameId).any { it.inventory > 0 }) { "Bottle a release before starting a campaign." }
            db.execSQL("UPDATE games SET cash = cash - ?, campaign_active = 1 WHERE id = ?", arrayOf<Any>(CAMPAIGN_COST, gameId))
            recordTransaction(db, current, "Marketing campaign for next quarter", -CAMPAIGN_COST)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun enterCompetition(gameId: Long, releaseId: Long): Boolean {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val current = game(gameId) ?: error("Saved game $gameId was not found")
            val release = releases(gameId).firstOrNull { it.id == releaseId }
                ?: error("Release $releaseId was not found.")
            val turn = competitionTurn(current.year, current.quarter)
            require(release.inventory > 0) { "A release must have inventory to enter." }
            require(release.lastCompetitionTurn != turn) { "This release has already entered this quarter." }
            require(current.cash >= COMPETITION_ENTRY_COST) { "Not enough cash for the entry fee." }
            val won = competitionRandom.nextInt(100) < competitionChance(release.quality)
            db.execSQL("UPDATE games SET cash = cash - ? WHERE id = ?", arrayOf<Any>(COMPETITION_ENTRY_COST, gameId))
            db.execSQL(
                "UPDATE releases SET award_active = ?, last_competition_turn = ? WHERE id = ? AND game_id = ?",
                arrayOf<Any>(if (won) 1 else 0, turn, releaseId, gameId),
            )
            recordTransaction(db, current, "Competition entry: ${release.name}", -COMPETITION_ENTRY_COST)
            db.insertOrThrow("events", null, ContentValues().apply {
                put("game_id", gameId)
                put("date", "${current.quarter}-${current.year}")
                put("description", if (won) {
                    "${release.name} won an award! Next quarter's demand gets a 50% boost."
                } else {
                    "${release.name} did not win an award this quarter."
                })
            })
            db.setTransactionSuccessful()
            return won
        } finally {
            db.endTransaction()
        }
    }

    fun emergencyFunding(gameId: Long) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val current = game(gameId) ?: error("Saved game $gameId was not found")
            require(current.cash < PRODUCTION_COST && batches(gameId).isEmpty() &&
                releases(gameId).none { it.inventory > 0 }) {
                "Emergency funding is only available when no batches or bottled inventory remain."
            }
            val amount = EMERGENCY_CASH - current.cash
            businessState(gameId)
            db.execSQL("UPDATE games SET cash = ? WHERE id = ?", arrayOf<Any>(EMERGENCY_CASH, gameId))
            db.execSQL("UPDATE business SET debt = debt + ? WHERE game_id = ?", arrayOf<Any>(amount, gameId))
            recordTransaction(db, current, "Emergency funding", amount)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun recordTransaction(db: SQLiteDatabase, game: Game, description: String, amount: Double) {
        val date = "${game.quarter}-${game.year}"
        db.insertOrThrow("ledger", null, ContentValues().apply {
            put("game_id", game.id)
            put("date", date)
            put("description", description)
            put("amount", amount)
        })
        db.insertOrThrow("events", null, ContentValues().apply {
            put("game_id", game.id)
            put("date", date)
            put("description", "$description: ${money(amount)}.")
        })
    }

    fun events(gameId: Long): List<GameEvent> = readableDatabase.query(
        "events",
        arrayOf("date", "description"),
        "game_id = ?",
        arrayOf(gameId.toString()),
        null,
        null,
        "id DESC",
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(GameEvent(cursor.getString(0), cursor.getString(1)))
        }
    }

    fun ledger(gameId: Long): List<LedgerEntry> = readableDatabase.query(
        "ledger",
        arrayOf("description", "amount", "date"),
        "game_id = ?",
        arrayOf(gameId.toString()),
        null,
        null,
        "id DESC",
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(LedgerEntry(cursor.getString(0), cursor.getDouble(1), cursor.getString(2)))
            }
        }
    }

    fun businessState(gameId: Long): BusinessState {
        check(game(gameId) != null) { "Saved game was not found." }
        writableDatabase.execSQL("INSERT OR IGNORE INTO business (game_id) VALUES (?)", arrayOf(gameId))
        return readableDatabase.rawQuery("SELECT cooldown, demand_quarters, demand_type, cost_quarters, weather_quarters, debt, negative_quarters, outcome FROM business WHERE game_id = ?",
            arrayOf(gameId.toString())).use { cursor ->
            check(cursor.moveToFirst())
            BusinessState(cursor.getInt(0), cursor.getInt(1), cursor.getString(2), cursor.getInt(3), cursor.getInt(4), cursor.getDouble(5), cursor.getInt(6), cursor.getString(7))
        }
    }

    fun takeLoan(gameId: Long, amount: Double) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val current = game(gameId) ?: error("Saved game was not found.")
            val state = businessState(gameId)
            require(current.parentId == null && state.outcome.isEmpty()) { "This game is over." }
            require(amount in listOf(50_000.0, 100_000.0, 250_000.0) && state.debt + amount <= LOAN_LIMIT) { "Loan exceeds the available credit limit." }
            db.execSQL("UPDATE games SET cash = cash + ? WHERE id = ?", arrayOf<Any>(amount, gameId))
            db.execSQL("UPDATE business SET debt = debt + ? WHERE game_id = ?", arrayOf<Any>(amount, gameId))
            recordTransaction(db, current, "Bank loan", amount)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun buyoutOffer(gameId: Long): Standing? {
        val current = game(gameId) ?: error("Saved game was not found.")
        if (current.parentId != null || current.cash > BUYOUT_CASH_LIMIT || businessState(gameId).outcome.isNotEmpty()) return null
        val companies = standings(gameId)
        val price = companies.first { it.game.id == gameId }.acquisitionPrice
        return companies.filter { it.game.id != gameId && it.game.cash >= price }.maxByOrNull { it.game.cash }
    }

    fun acceptBuyout(gameId: Long, buyerId: Long) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val offer = buyoutOffer(gameId) ?: error("No buyout offer is available.")
            require(offer.game.id == buyerId) { "This offer is no longer available." }
            val current = game(gameId) ?: error("Saved game was not found.")
            val price = standings(gameId).first { it.game.id == gameId }.acquisitionPrice
            db.execSQL("UPDATE games SET cash = cash - ? WHERE id = ?", arrayOf<Any>(price, buyerId))
            listOf("warehouses", "batches", "releases", "recipes").forEach { table ->
                db.execSQL("UPDATE $table SET game_id = ? WHERE game_id = ?", arrayOf<Any>(buyerId, gameId))
            }
            db.execSQL("UPDATE business SET outcome = ? WHERE game_id = ?", arrayOf<Any>("Sold to ${offer.game.distilleryName} for ${money(price)}", gameId))
            recordEvent(db, current, "Accepted ${offer.game.distilleryName}'s ${money(price)} buyout offer. Your game has ended.")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun repayFunding(gameId: Long) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val current = game(gameId) ?: error("Saved game was not found.")
            val debt = businessState(gameId).debt
            require(debt > 0 && current.cash >= debt) { "Not enough cash to repay the outstanding funding." }
            db.execSQL("UPDATE games SET cash = cash - ? WHERE id = ?", arrayOf<Any>(debt, gameId))
            db.execSQL("UPDATE business SET debt = 0 WHERE game_id = ?", arrayOf(gameId))
            recordTransaction(db, current, "Funding repayment", -debt)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun recipes(gameId: Long): List<ReleaseRecipe> = readableDatabase.rawQuery(
        """SELECT r.id, r.name, r.type, r.grade, r.cask, r.target_age, r.proof, r.next_edition,
                  COALESCE(SUM(b.revenue), 0), COALESCE(MAX(MAX(b.peak_popularity, b.inherited_popularity)), 0)
           FROM recipes r LEFT JOIN releases b ON b.recipe_id = r.id AND b.game_id = r.game_id
           WHERE r.game_id = ? GROUP BY r.id ORDER BY r.id""", arrayOf(gameId.toString()),
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(ReleaseRecipe(cursor.getLong(0), cursor.getString(1), cursor.getString(2),
                ProductionGrade.valueOf(cursor.getString(3)), Cask.valueOf(cursor.getString(4)),
                cursor.getInt(5), cursor.getInt(6), cursor.getInt(7), cursor.getDouble(8), cursor.getDouble(9)))
        }
    }

    fun repeatRecipe(gameId: Long, recipeId: Long, warehouseId: Long, barrels: Int) {
        val recipe = recipes(gameId).firstOrNull { it.id == recipeId } ?: error("Recipe was not found.")
        addBatch(gameId, warehouseId, "${recipe.name} · Edition ${recipe.nextEdition}", barrels,
            recipe.type, recipe.grade, recipe.cask, recipe.id)
    }

    fun retireBatch(gameId: Long, batchId: Long) {
        val current = game(gameId) ?: error("Saved game was not found.")
        val batch = batches(gameId).firstOrNull { it.id == batchId } ?: error("Batch was not found.")
        require(maturedYield(batch.barrels, 80, batch.ageMonths, batch.type, batch.yieldFactor) == 0) { "Only depleted batches can be retired." }
        writableDatabase.beginTransaction()
        try {
            check(writableDatabase.delete("batches", "id = ? AND game_id = ?", arrayOf(batchId.toString(), gameId.toString())) == 1)
            recordEvent(writableDatabase, current, "Retired depleted batch ${batch.name}.")
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
    }

    fun protectWarehouse(gameId: Long, warehouseId: Long, action: String) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val current = game(gameId) ?: error("Saved game was not found.")
            val warehouse = warehouses(gameId).firstOrNull { it.id == warehouseId } ?: error("Warehouse was not found.")
            val values = ContentValues()
            val cost = when (action) {
                "Repair" -> {
                    require(warehouse.condition < 100) { "This warehouse is already in good condition." }
                    values.put("condition", 100)
                    maintenanceCost(warehouse.capacity)
                }
                "Safety" -> {
                    require(!warehouse.safety) { "Safety upgrades are already installed." }
                    values.put("safety", 1)
                    warehouse.capacity * SAFETY_COST_PER_CAPACITY
                }
                "Insurance" -> {
                    values.put("insured", if (warehouse.insured) 0 else 1)
                    0.0
                }
                else -> error("Unknown protection action.")
            }
            require(current.cash >= cost || cost == 0.0) { "Not enough cash for warehouse protection." }
            check(db.update("warehouses", values, "id = ? AND game_id = ?", arrayOf(warehouseId.toString(), gameId.toString())) == 1)
            db.execSQL("UPDATE games SET cash = cash - ? WHERE id = ?", arrayOf<Any>(cost, gameId))
            recordTransaction(db, current, "$action: ${warehouse.name}", -cost)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun rivalGames(gameId: Long): List<Game> = readableDatabase.rawQuery(
        "SELECT * FROM games WHERE parent_id = ? AND acquired = 0 ORDER BY id", arrayOf(gameId.toString()),
    ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.toGame()) } }

    fun marketReach(gameId: Long): Int = (game(gameId) ?: error("Saved game was not found.")).marketSize +
        readableDatabase.rawQuery(
            "SELECT COALESCE(SUM(market_size), 0) FROM games WHERE acquired_by = ?", arrayOf(gameId.toString()),
        ).use { cursor -> cursor.moveToFirst(); cursor.getInt(0) }

    private fun ensureWorld(gameId: Long) {
        val current = game(gameId) ?: error("Saved game was not found.")
        require(current.parentId == null) { "Only player games have a rival world." }
        val exists = readableDatabase.rawQuery("SELECT COUNT(*) FROM games WHERE parent_id = ?", arrayOf(gameId.toString()))
            .use { it.moveToFirst(); it.getInt(0) > 0 }
        val expanded = readableDatabase.rawQuery("SELECT world_expanded FROM games WHERE id = ?", arrayOf(gameId.toString()))
            .use { it.moveToFirst(); it.getInt(0) != 0 }
        if (exists && expanded) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val profiles = if (exists) rivalProfiles.drop(4) else rivalProfiles
            profiles.forEach { profile ->
                val name = profile.name
                val id = db.insertOrThrow("games", null, ContentValues().apply {
                    put("distillery_name", name)
                    put("player_name", profile.strategy.label)
                    put("year", current.year)
                    put("quarter", current.quarter)
                    put("cash", profile.capital)
                    put("parent_id", gameId)
                    put("started_turn", current.startedTurn)
                    put("market_size", profile.reach)
                    put("rival_profile", profile.key)
                })
                addWarehouse(id, "$name Rickhouse", profile.capacity)
                val warehouse = warehouses(id).single()
                repeat(3) { batch ->
                    val before = batches(id).map { it.id }.toSet()
                    addBatch(id, warehouse.id, profile.flagships[batch % profile.flagships.size], profile.barrels,
                        profile.type, profile.grade, profile.cask)
                    val produced = batches(id).single { it.id !in before }
                    val age = profile.age * (batch + 1) / 3
                    db.execSQL("UPDATE batches SET age_months = ? WHERE id = ?", arrayOf<Any>(age, produced.id))
                    val storage = age / 3 * produced.barrels * BARREL_COST
                    db.execSQL("UPDATE games SET cash = cash - ? WHERE id = ?", arrayOf<Any>(storage, id))
                }
                val oldest = batches(id).maxBy { it.ageMonths }
                bottleRival(game(id) ?: error("Rival was not found."), oldest, profile)
            }
            db.execSQL("UPDATE games SET world_expanded = 1 WHERE id = ?", arrayOf(gameId))
            recordEvent(db, current, "Independent distilleries and major spirits groups compete in your market.")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun quarterlyOperatingCost(gameId: Long): Double {
        val state = businessState(gameId)
        return state.debt * 0.01 + warehouses(gameId).sumOf { warehouse ->
            warehouse.barrelsStored * BARREL_COST * state.storageFactor +
                warehouse.capacity * WAREHOUSE_OVERHEAD_PER_BARREL +
                if (warehouse.insured) warehouse.capacity * INSURANCE_PER_CAPACITY else 0.0
        }
    }

    fun standings(gameId: Long): List<Standing> {
        ensureWorld(gameId)
        return (listOf(game(gameId) ?: error("Saved game was not found.")) + rivalGames(gameId)).map { company ->
            val stock = batches(company.id)
            val releases = releases(company.id)
            val warehouses = warehouses(company.id)
            val assets = warehouses.sumOf { warehouseCost(it.capacity) * it.condition / 100 } +
                stock.sumOf { maturedYield(it.barrels, 100, it.ageMonths, it.type, it.yieldFactor) *
                    suggestedPrice(it.quality, 100) * 0.6 } +
                releases.sumOf { it.inventory * minOf(it.price, suggestedPrice(it.quality, it.proof, it.special)) * 0.6 }
            val now = competitionTurn(company.year, company.quarter)
            val recent = ledger(company.id).filter {
                val pieces = it.date.split('-')
                val quarter = pieces[0].toInt()
                val year = pieces[1].toInt()
                competitionTurn(year, quarter) in (now - 3)..now
            }
            val sales = recent.filter { it.description.startsWith("Sold ") }.sumOf { it.amount }
            val profit = recent.filter { !it.description.startsWith("Built ") &&
                !it.description.startsWith("Acquired ") && it.description != "Emergency funding" &&
                it.description != "Funding repayment" && it.description != "Bank loan" && !it.description.startsWith("Safety:") }.sumOf { it.amount }
            val reputation = if (releases.isEmpty()) 0 else releases.map { it.quality }.average().toInt()
            val liability = warehouses.sumOf { maintenanceCost(it.capacity) * (100 - it.condition) / 100 }
            val debt = businessState(company.id).debt
            val portfolio = recipes(company.id)
            val brandValue = portfolio.sumOf { it.popularity * suggestedPrice(75, it.proof) * 2.0 }
            Standing(company, company.cash + assets + brandValue - liability - debt, profit, sales, reputation, assets,
                roundedPrice(maxOf(10_000.0, assets * 1.25 + maxOf(0.0, profit) * 2 + brandValue)), stock.sumOf { it.barrels },
                releases.sumOf { it.inventory.toLong() }, quarterlyOperatingCost(company.id), liability, debt, brandValue, portfolio, marketReach(company.id))
        }.sortedByDescending { it.netWorth }
    }

    fun acquireRival(gameId: Long, rivalId: Long) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val current = game(gameId) ?: error("Saved game was not found.")
            val root = current.parentId ?: gameId
            require(!current.acquired && businessState(root).outcome.isEmpty()) { "This company is no longer operating." }
            val rival = standings(root).firstOrNull { it.game.id == rivalId && it.game.parentId == root && it.game.id != gameId }
                ?: error("This rival is not available for acquisition.")
            require(current.cash >= rival.acquisitionPrice) { "Not enough cash to acquire this rival." }
            db.execSQL("UPDATE games SET cash = cash - ? WHERE id = ?", arrayOf<Any>(rival.acquisitionPrice, gameId))
            // Cash and history stay with the seller. Only operating assets transfer.
            listOf("warehouses", "batches", "releases", "recipes").forEach { table ->
                db.execSQL("UPDATE $table SET game_id = ? WHERE game_id = ?", arrayOf<Any>(gameId, rivalId))
            }
            db.execSQL("UPDATE releases SET award_active = 0 WHERE game_id = ? AND last_competition_turn < ?",
                arrayOf<Any>(gameId, competitionTurn(current.year, current.quarter)))
            db.execSQL("UPDATE games SET acquired_by = ? WHERE acquired_by = ?", arrayOf<Any>(gameId, rivalId))
            db.execSQL("UPDATE games SET acquired = 1, acquired_by = ? WHERE id = ?", arrayOf<Any>(gameId, rivalId))
            recordTransaction(db, current, "Acquired ${rival.game.distilleryName} operating assets", -rival.acquisitionPrice)
            if (current.parentId != null) recordEvent(db, game(root) ?: error("World was not found."),
                "${current.distilleryName} acquired ${rival.game.distilleryName}'s portfolio and warehouses for ${money(rival.acquisitionPrice)}.")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun recordEvent(db: SQLiteDatabase, game: Game, text: String) {
        db.insertOrThrow("events", null, ContentValues().apply {
            put("game_id", game.id)
            put("date", "${game.quarter}-${game.year}")
            put("description", text)
        })
    }

    private fun applyBusinessRisk(current: Game) {
        val db = writableDatabase
        val state = businessState(current.id)
        if (state.cooldown > 0) return
        val stock = batches(current.id)
        val warehouses = warehouses(current.id)
        val occupied = warehouses.filter { it.barrelsStored > 0 }
        val risks = BusinessRisk.entries.filter {
            when (it) {
                BusinessRisk.CASK -> stock.isNotEmpty()
                BusinessRisk.WEATHER, BusinessRisk.FIRE, BusinessRisk.STRUCTURE -> occupied.isNotEmpty()
                BusinessRisk.DEMAND -> current.parentId == null && state.demandQuarters == 0
                BusinessRisk.COST -> current.parentId == null && state.costQuarters == 0
            }
        }
        val draw = businessRandom.nextDouble()
        var threshold = 0.0
        val selected = risks.firstOrNull { risk ->
            val multiplier = if (risk == BusinessRisk.FIRE || risk == BusinessRisk.STRUCTURE) {
                occupied.map { (if (it.safety) 0.4 else 1.0) * (if (it.condition < 40) 2.0 else 1.0) }.average()
            } else 1.0
            threshold += quarterlyChance(risk.annualChance) * multiplier
            draw < threshold
        } ?: return
        db.execSQL("UPDATE business SET cooldown = 3 WHERE game_id = ?", arrayOf(current.id))
        when (selected) {
            BusinessRisk.DEMAND -> {
                val type = spiritTypes[businessRandom.nextInt(spiritTypes.size)]
                val root = current.parentId ?: current.id
                (listOf(game(root) ?: error("World was not found.")) + rivalGames(root)).forEach { company ->
                    businessState(company.id)
                    db.execSQL("UPDATE business SET demand_quarters = 3, demand_type = ? WHERE game_id = ?", arrayOf<Any>(type, company.id))
                    recordEvent(db, company.copy(year = current.year, quarter = current.quarter),
                        "Changing tastes: cocktail drinkers move away from $type. Demand falls 20% for three quarters; other styles gain 5%.")
                }
            }
            BusinessRisk.COST -> {
                val root = current.parentId ?: current.id
                (listOf(game(root) ?: error("World was not found.")) + rivalGames(root)).forEach { company ->
                    businessState(company.id)
                    db.execSQL("UPDATE business SET cost_quarters = 2 WHERE game_id = ?", arrayOf(company.id))
                    recordEvent(db, company.copy(year = current.year, quarter = current.quarter),
                        "Supply shock: production costs rise 20% for two quarters.")
                }
            }
            BusinessRisk.CASK -> {
                val batch = stock[businessRandom.nextInt(stock.size)]
                db.execSQL("UPDATE batches SET yield_factor = yield_factor * 0.94 WHERE id = ?", arrayOf(batch.id))
                recordEvent(db, current, "Defective casks in ${batch.name}: 6% of remaining volume lost.")
            }
            BusinessRisk.WEATHER -> {
                db.execSQL("UPDATE business SET weather_quarters = 2 WHERE game_id = ?", arrayOf(current.id))
                recordEvent(db, current, "Severe weather: barrel storage costs rise 20% for two quarters.")
            }
            BusinessRisk.FIRE, BusinessRisk.STRUCTURE -> {
                val warehouse = occupied[businessRandom.nextInt(occupied.size)]
                val loss = if (selected == BusinessRisk.FIRE) (if (warehouse.safety) 0.25 else 0.6) else 0.15
                val lostAssets = stock.filter { it.warehouseId == warehouse.id }.sumOf {
                    maturedYield(it.barrels, 100, it.ageMonths, it.type, it.yieldFactor) * suggestedPrice(it.quality, 100) * 0.6 * loss
                }
                db.execSQL("UPDATE batches SET yield_factor = yield_factor * ? WHERE warehouse_id = ?", arrayOf<Any>(1 - loss, warehouse.id))
                db.execSQL("UPDATE warehouses SET condition = 20 WHERE id = ?", arrayOf(warehouse.id))
                val repairs = maintenanceCost(warehouse.capacity)
                db.execSQL("UPDATE games SET cash = cash - ? WHERE id = ?", arrayOf<Any>(repairs, current.id))
                recordTransaction(db, current, "${selected.label}: ${warehouse.name} emergency work", -repairs)
                if (warehouse.insured) {
                    val payout = roundedPrice((repairs + lostAssets) * 0.75)
                    db.execSQL("UPDATE games SET cash = cash + ? WHERE id = ?", arrayOf<Any>(payout, current.id))
                    recordTransaction(db, current, "Insurance claim: ${warehouse.name}", payout)
                }
                recordEvent(db, current, "${selected.label}: ${warehouse.name} lost ${(loss * 100).toInt()}% of aging volume. Repair before adding batches.")
            }
        }
    }

    fun nextTurn(gameId: Long): Game {
        val db = writableDatabase
        db.beginTransaction()
        try {
            ensureWorld(gameId)
            val current = game(gameId) ?: error("Saved game was not found.")
            require(businessState(gameId).outcome.isEmpty()) { "This game is over." }
            val rivals = rivalGames(gameId)
            val quarter = current.quarter % 4 + 1
            val totalReach = marketReach(gameId) + rivals.sumOf { marketReach(it.id) }
            val shared = spiritTypes.associateWith { marketCapacity(it, quarter, false) * totalReach * 3 / 4 }.toMutableMap()
            val companies = (listOf(current) + rivals).let { list ->
                val offset = (competitionTurn(current.year, current.quarter) % list.size).toInt()
                list.drop(offset) + list.take(offset)
            }
            companies.forEach { company ->
                applyBusinessRisk(company.copy(quarter = quarter, year = company.year + if (company.quarter == 4) 1 else 0))
            }
            companies.forEach { company ->
                if (company.parentId != null) manageRival(game(company.id) ?: error("Rival was not found."))
                advanceQuarter(company.id, shared)
            }
            if (businessState(gameId).outcome.isEmpty() && businessRandom.nextDouble() < quarterlyChance(0.08)) {
                consolidateRivals(gameId)
            }
            db.setTransactionSuccessful()
            return game(gameId) ?: error("Saved game disappeared.")
        } finally {
            db.endTransaction()
        }
    }

    private fun profile(company: Game): RivalProfile =
        rivalProfiles.firstOrNull { it.key == company.rivalProfile } ?: rivalProfiles.first()

    private fun bottleRival(company: Game, batch: Batch, profile: RivalProfile) {
        val proof = batch.recipeId?.let { id -> recipes(company.id).first { it.id == id }.proof } ?: profile.proof
        val special = profile.strategy == RivalStrategy.HERITAGE &&
            specialReleaseEligible(batch.ageMonths, bottledQuality(batch.quality, batch.ageMonths, proof)) &&
            (game(company.id) ?: error("Rival was not found.")).cash >= batch.barrels * SPECIAL_RELEASE_COST_PER_BARREL
        val price = tierPrice(suggestedPrice(bottledQuality(batch.quality, batch.ageMonths, proof), proof, special), profile.tier)
        releaseBatch(company.id, batch.id, proof, price, special)
    }

    private fun consolidateRivals(root: Long) {
        val companies = standings(root).filter { it.game.parentId == root }
        val buyers = companies.filter { it.game.marketSize >= 4 }
        val target = companies.filter { it.game.marketSize < 4 && (it.brandValue > 0 || it.game.cash < it.storageCost * 4) }
            .sortedByDescending { it.brandValue }.firstOrNull { seller ->
                buyers.any { it.game.cash >= seller.acquisitionPrice + (it.storageCost + seller.storageCost) * 8 }
            } ?: return
        val buyer = buyers.filter { it.game.cash >= target.acquisitionPrice + (it.storageCost + target.storageCost) * 8 }
            .maxBy { it.game.cash }
        acquireRival(buyer.game.id, target.game.id)
    }

    private fun manageRival(company: Game) {
        val profile = profile(company)
        val stock = batches(company.id)
        stock.filter { it.ageMonths >= (if (it.recipeId != null) recipes(company.id).first { recipe -> recipe.id == it.recipeId }.targetAge else profile.age) ||
            (company.cash < quarterlyOperatingCost(company.id) * 3 && it.ageMonths >= 12) }.forEach {
            if (maturedYield(it.barrels, profile.proof, it.ageMonths, it.type, it.yieldFactor) > 0) bottleRival(company, it, profile)
            else if (maturedYield(it.barrels, 80, it.ageMonths, it.type, it.yieldFactor) == 0) retireBatch(company.id, it.id)
        }
        val warehouse = warehouses(company.id).firstOrNull { it.capacity - it.barrelsStored >= profile.barrels && it.condition > 20 }
        val current = game(company.id) ?: error("Rival was not found.")
        val recipe = recipes(company.id).minByOrNull { it.nextEdition }
        val cost = profile.barrels * (recipe?.grade ?: profile.grade).cost * businessState(company.id).productionFactor
        val reserve = if (profile.strategy == RivalStrategy.CRAFT) 4 else 8
        if (warehouse != null && current.cash >= cost + quarterlyOperatingCost(company.id) * reserve && batches(company.id).size < 12) {
            if (recipe != null) repeatRecipe(company.id, recipe.id, warehouse.id, profile.barrels)
            else addBatch(company.id, warehouse.id, profile.flagships[company.quarter % profile.flagships.size],
                profile.barrels, profile.type, profile.grade, profile.cask)
        }
        warehouses(company.id).filter { it.condition < 40 }.forEach {
            if ((game(company.id) ?: error("Rival was not found.")).cash >= maintenanceCost(it.capacity)) protectWarehouse(company.id, it.id, "Repair")
        }
        if ((game(company.id) ?: error("Rival was not found.")).cash < PRODUCTION_COST &&
            batches(company.id).isEmpty() && releases(company.id).none { it.inventory > 0 }) emergencyFunding(company.id)
    }

    private fun advanceQuarter(gameId: Long, shared: MutableMap<String, Int>): Game {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val current = game(gameId) ?: error("Saved game $gameId was not found")
            val quarter = if (current.quarter == 4) 1 else current.quarter + 1
            val year = current.year + if (current.quarter == 4) 1 else 0
            val date = "$quarter-$year"
            db.execSQL("UPDATE batches SET age_months = age_months + 3 WHERE game_id = ?", arrayOf(gameId))
            val state = businessState(gameId)
            val cost = quarterlyOperatingCost(gameId)
            val cash = current.cash - cost
            db.update(
                "games",
                ContentValues().apply {
                    put("year", year)
                    put("quarter", quarter)
                    put("cash", cash)
                    put("campaign_active", 0)
                },
                "id = ?",
                arrayOf(gameId.toString()),
            )
            // Oldest releases fill a shared seasonal market; splitting batches cannot create demand.
            spiritTypes.forEach { type ->
                var marketRemaining = minOf(marketCapacity(type, quarter, current.campaignActive) * marketReach(gameId), shared.getValue(type))
                releases(gameId).filter { it.type == type && it.inventory > 0 }.forEach { release ->
                    val sold = minOf(release.inventory, marketRemaining,
                        quarterlyDemand(release.quality, release.proof, release.price, marketFactor(type, quarter) * state.demandFactor(type),
                            release.special, current.campaignActive, release.awardActive, release.inheritedPopularity))
                    if (sold > 0) {
                        marketRemaining -= sold
                        shared[type] = shared.getValue(type) - sold
                        val proceeds = sold * release.price
                        db.execSQL("UPDATE releases SET inventory = inventory - ?, revenue = revenue + ? WHERE id = ?",
                            arrayOf<Any>(sold, proceeds, release.id))
                        if (sold >= 20) {
                            val priceRatio = suggestedPrice(release.quality, release.proof, release.special) / release.price
                            val factors = marketFactor(type, quarter) * state.demandFactor(type) * priceRatio * priceRatio *
                                (if (release.special) 1.25 else 1.0) * (if (current.campaignActive) 1.5 else 1.0) *
                                (if (release.awardActive) 1.5 else 1.0)
                            db.execSQL("UPDATE releases SET peak_popularity = MAX(peak_popularity, ?) WHERE id = ?",
                                arrayOf<Any>(minOf(150.0, sold / factors * 1.25), release.id))
                        }
                        db.execSQL("UPDATE games SET cash = cash + ? WHERE id = ?", arrayOf<Any>(proceeds, gameId))
                        recordTransaction(db, current.copy(quarter = quarter, year = year), "Sold $sold cases of ${release.name}", proceeds)
                        val distribution = sold * DISTRIBUTION_COST_PER_CASE
                        db.execSQL("UPDATE games SET cash = cash - ? WHERE id = ?", arrayOf<Any>(distribution, gameId))
                        recordTransaction(db, current.copy(quarter = quarter, year = year), "Distribution: ${release.name}", -distribution)
                    }
                }
            }
            db.execSQL("UPDATE releases SET award_active = 0 WHERE game_id = ?", arrayOf(gameId))
            if (current.campaignActive) {
                db.insertOrThrow("events", null, ContentValues().apply {
                    put("game_id", gameId)
                    put("date", date)
                    put("description", "Marketing campaign ran this quarter and has ended.")
                })
            }
            if (cost > 0) {
                db.insertOrThrow(
                    "ledger",
                    null,
                    ContentValues().apply {
                        put("game_id", gameId)
                        put("date", date)
                        put("description", "Storage, warehouse overhead, insurance and funding interest")
                        put("amount", -cost)
                    },
                )
            }
            db.insertOrThrow(
                "events",
                null,
                ContentValues().apply {
                    put("game_id", gameId)
                    put("date", date)
                    put("description", if (cost > 0) "Quarterly operating cost: ${money(cost)}." else "A new quarter begins.")
                },
            )
            warehouses(gameId).filter { it.condition in 40..42 }.forEach {
                recordEvent(db, current.copy(quarter = quarter, year = year), "${it.name} needs maintenance; deteriorating buildings face higher structural and fire risk.")
            }
            db.execSQL("UPDATE warehouses SET condition = MAX(0, condition - 2) WHERE game_id = ?", arrayOf(gameId))
            db.execSQL("""UPDATE business SET cooldown = MAX(0, cooldown - 1),
                demand_quarters = MAX(0, demand_quarters - 1),
                cost_quarters = MAX(0, cost_quarters - 1), weather_quarters = MAX(0, weather_quarters - 1)
                WHERE game_id = ?""", arrayOf(gameId))
            if (current.parentId == null) {
                val finalCash = (game(gameId) ?: error("Saved game disappeared.")).cash
                val negative = if (finalCash < 0) state.negativeQuarters + 1 else 0
                db.execSQL("UPDATE business SET negative_quarters = ?, outcome = ? WHERE game_id = ?",
                    arrayOf<Any>(negative, if (negative >= 3) "Insolvent after three consecutive negative quarters" else "", gameId))
                if (negative >= 3) recordEvent(db, current.copy(year = year, quarter = quarter), "Insolvency: three consecutive negative quarters. Your game has ended.")
            }
            db.setTransactionSuccessful()
            return game(gameId) ?: error("Saved game $gameId disappeared")
        } finally {
            db.endTransaction()
        }
    }

    private fun android.database.Cursor.toGame() = Game(
        getLong(getColumnIndexOrThrow("id")),
        getString(getColumnIndexOrThrow("distillery_name")),
        getString(getColumnIndexOrThrow("player_name")),
        getInt(getColumnIndexOrThrow("year")),
        getInt(getColumnIndexOrThrow("quarter")),
        getDouble(getColumnIndexOrThrow("cash")),
        getInt(getColumnIndexOrThrow("campaign_active")) != 0,
        if (isNull(getColumnIndexOrThrow("parent_id"))) null else getLong(getColumnIndexOrThrow("parent_id")),
        getInt(getColumnIndexOrThrow("acquired")) != 0,
        getLong(getColumnIndexOrThrow("started_turn")),
        getInt(getColumnIndexOrThrow("market_size")),
        getString(getColumnIndexOrThrow("rival_profile")),
    )

    companion object {
        const val STARTING_CASH = 250_000.0
        const val EMERGENCY_CASH = 100_000.0
        const val PRODUCTION_COST = 2_000.0
        const val BARREL_COST = 100.0
    }
}

fun money(amount: Double): String = "$" + "%,.2f".format(java.util.Locale.US, amount)
