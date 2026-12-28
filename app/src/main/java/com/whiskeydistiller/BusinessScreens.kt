package com.whiskeydistiller

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun IndustryScreen(
    game: Game,
    standings: List<Standing>,
    warehouses: Map<Long, List<Warehouse>>,
    batches: Map<Long, List<Batch>>,
    onAcquire: (Standing) -> Unit,
) {
    var inspecting by remember { mutableStateOf<Standing?>(null) }
    HelpSummary("Industry standings", "${standings.size} companies · ranked by net worth",
        "Rank includes cash, conservatively valued stock, buildings and brands, less maintenance and debt. Operating cash flow is not accounting profit. Sales share compares active distilleries over four quarters.\nYears tracked: ${(competitionTurn(game.year, game.quarter) - game.startedTurn) / 4.0}. Older saves begin tracking at the business update.")
    val totalSales = standings.sumOf { it.sales }
    standings.forEachIndexed { index, company ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${index + 1}. ${company.game.distilleryName}${if (company.game.id == game.id) " (You)" else ""}",
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Net worth ${money(company.netWorth)} · cash ${money(company.game.cash)}")
                if (company.game.parentId != null) {
                    val profile = rivalProfiles.firstOrNull { it.key == company.game.rivalProfile }
                    profile?.let {
                        HelpSummary(it.strategy.label, "${it.type} · ${it.tier.label}",
                            "${it.strategy.description}\n${it.grade.label}, ${it.proof} proof.\nPortfolio: ${company.portfolio.joinToString { recipe -> recipe.name }}")
                    }
                }
                if (company.debt > 0) Text("Funding debt ${money(company.debt)} (deducted from net worth)")
                HelpSummary("Performance", "Sales share ${"%.1f".format(if (totalSales > 0) 100 * company.sales / totalSales else 0.0)}%",
                    "Four-quarter operating cash flow: ${money(company.profit)}.\nSales: ${money(company.sales)}.\nReputation: ${company.reputation}/100.\nBrand value: ${money(company.brandValue)}.")
                if (company.game.id != game.id) {
                    OutlinedButton(onClick = { inspecting = company }) { Text("Inspect acquisition: ${money(company.acquisitionPrice)}") }
                }
            }
        }
    }
    inspecting?.let { company ->
        AlertDialog(
            onDismissRequest = { inspecting = null },
            title = { Text("Acquire ${company.game.distilleryName}?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Price ${money(company.acquisitionPrice)}; available cash ${money(game.cash)}.")
                    Text("Transfers warehouses, aging batches, bottled inventory, recipes, and the seller's market reach. Seller cash, debt and history do not transfer. No automatic repairs or fresh stock.")
                    Text("${company.barrels} aging barrels · ${company.cases} bottled cases")
                    Text("Next-quarter operating cost ${money(company.storageCost)} · maintenance liability ${money(company.maintenanceLiability)}")
                    Text("Included lineage value ${money(company.brandValue)} · market reach ${company.marketReach}")
                    company.portfolio.forEach {
                        Text("${it.name}: ${it.type}, target ${it.targetAge} months, ${it.proof} proof, brand demand ${"%.1f".format(it.popularity)}.")
                    }
                    warehouses.getValue(company.game.id).forEach {
                        Text("${it.name}: ${it.capacity} capacity, condition ${it.condition}/100, ${if (it.insured) "insured" else "uninsured"}.")
                    }
                    batches.getValue(company.game.id).forEach {
                        Text("${it.name}: ${it.ageMonths} months, quality ${it.quality}, ${it.barrels} barrels, remaining volume ${"%.1f".format(100 * remainingSpirit(it.ageMonths, it.type, it.yieldFactor))}%.")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { onAcquire(company); inspecting = null }, enabled = game.cash >= company.acquisitionPrice) {
                    Text("Acquire assets")
                }
            },
            dismissButton = { TextButton(onClick = { inspecting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
internal fun LineageScreen(
    recipes: List<ReleaseRecipe>,
    warehouses: List<Warehouse>,
    cash: Double,
    productionFactor: Double,
    onRepeat: (ReleaseRecipe, Warehouse, Int) -> Unit,
) {
    var selected by remember { mutableStateOf<ReleaseRecipe?>(null) }
    var warehouseId by remember { mutableStateOf<Long?>(null) }
    var barrels by remember { mutableStateOf("1") }
    HelpSummary("Release lineages", "Build a brand. Repeat your success.",
        "Popular editions build brand demand. The next edition inherits a demand floor at equal or better quality. Price, market conditions and inventory still affect sales; awards do not transfer. New editions start at age zero with fresh quality variation.")
    if (recipes.isEmpty()) Text("Bottle a release to establish its lineage. Older bottled releases have no recorded recipe.")
    recipes.forEach { recipe ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(recipe.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("${recipe.type} · ${recipe.targetAge} months · ${recipe.proof} proof")
                HelpSummary("Edition ${recipe.nextEdition}", "Sales ${money(recipe.revenue)}",
                    "${recipe.grade.label}\n${recipe.cask.label}\nBrand demand benchmark: ${"%.1f".format(recipe.popularity)} cases before price and market effects. Produce a fresh batch using this recipe.")
                OutlinedButton(onClick = {
                    selected = recipe
                    warehouseId = warehouses.firstOrNull { it.barrelsStored < it.capacity && it.condition > 20 }?.id
                    barrels = "1"
                }) { Text("Produce next edition") }
            }
        }
    }
    selected?.let { recipe ->
        val warehouse = warehouses.firstOrNull { it.id == warehouseId }
        val count = barrels.toIntOrNull()
        val cost = (count ?: 0) * recipe.grade.cost * productionFactor
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text("${recipe.name} · Edition ${recipe.nextEdition}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(barrels, { barrels = it.filter(Char::isDigit) }, label = { Text("Barrels") }, singleLine = true)
                    Text("Production ${money(cost)} · available cash ${money(cash)}")
                    warehouses.filter { it.barrelsStored < it.capacity && it.condition > 20 }.forEach {
                        OutlinedButton(onClick = { warehouseId = it.id }) {
                            Text("${if (warehouseId == it.id) "Selected: " else ""}${it.name} (${it.capacity - it.barrelsStored} free)")
                        }
                    }
                    if (warehouse == null) Text("Build or repair a warehouse before producing.")
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        check(warehouse != null && count != null)
                        onRepeat(recipe, warehouse, count)
                        selected = null
                    },
                    enabled = count != null && count > 0 && warehouse != null &&
                        count <= warehouse.capacity - warehouse.barrelsStored && cost <= cash,
                ) { Text("Produce") }
            },
            dismissButton = { TextButton(onClick = { selected = null }) { Text("Cancel") } },
        )
    }
}
