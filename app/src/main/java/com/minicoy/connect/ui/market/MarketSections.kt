package com.minicoy.connect.ui.market

import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.SetMeal
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddBusiness
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.minicoy.connect.data.model.Business
import com.minicoy.connect.ui.appContainer
import com.minicoy.connect.ui.components.EmptyState
import com.minicoy.connect.ui.components.islandCard
import com.minicoy.connect.ui.motion.LineIcons
import com.minicoy.connect.ui.motion.SkeletonCards
import com.minicoy.connect.ui.motion.pressScale
import com.minicoy.connect.ui.social.SubScreen

/** Top of the Market tab: offers, places to eat, shops and markets, and "add your business". */
@Composable
fun MarketSections(onOpenBusiness: (String) -> Unit, onSeeAll: (String) -> Unit, onAddBusiness: () -> Unit, onClassifieds: (String) -> Unit = {}) {
    val container = appContainer()
    val vm: MarketHomeViewModel = viewModel { MarketHomeViewModel(container.marketRepository) }
    val s by vm.state.collectAsStateWithLifecycle()
    Column(verticalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickTile(Icons.Rounded.Sell, "Buy & sell", androidx.compose.ui.graphics.Color(0xFF2D6FB3), Modifier.weight(1f)) { onClassifieds("sell") }
            QuickTile(Icons.Rounded.SetMeal, "Today's catch", androidx.compose.ui.graphics.Color(0xFF1F8A8A), Modifier.weight(1f)) { onClassifieds("catch") }
            QuickTile(Icons.Rounded.Work, "Jobs", androidx.compose.ui.graphics.Color(0xFFD08A1E), Modifier.weight(1f)) { onClassifieds("jobs") }
        }
        MarketStrip("Offers", s.offers, { it.id }, if (s.offers.size > 3) ({ onSeeAll("offers") }) else null) { o ->
            OfferCard(o, onClick = { onOpenBusiness(o.businessId) })
        }
        MarketStrip("Eat", s.restaurants.take(12), { it.id }, if (s.restaurants.size > 3) ({ onSeeAll("restaurant") }) else null) { b ->
            BusinessCard(b, onClick = { onOpenBusiness(b.id) })
        }
        MarketStrip("Shops & markets", s.shops.take(12), { it.id }, if (s.shops.size > 3) ({ onSeeAll("shop") }) else null) { b ->
            BusinessCard(b, onClick = { onOpenBusiness(b.id) })
        }
        // Owners start here; it's also the friendly first-run prompt while the market is empty.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).pressScale(0.97f).islandCard(elevation = 6.dp)
                .background(MaterialTheme.colorScheme.surface).clickable(onClick = onAddBusiness).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.AddBusiness, null, tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(if (s.businesses.isEmpty() && !s.loading) "Be the first business on Maliku" else "Add your business", style = MaterialTheme.typography.titleMedium)
                Text("Restaurant, shop or market: menu, prices, offers and orders.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** "See all": every restaurant, every shop and market, or every live offer. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketListScreen(kind: String, onBack: () -> Unit, onOpenBusiness: (String) -> Unit) {
    val container = appContainer()
    val vm: MarketHomeViewModel = viewModel(key = "market-all") { MarketHomeViewModel(container.marketRepository) }
    val s by vm.state.collectAsStateWithLifecycle()
    val title = when (kind) { "offers" -> "Offers"; "restaurant" -> "Eat"; else -> "Shops & markets" }
    SubScreen(title, onBack) {
        PullToRefreshBox(isRefreshing = false, onRefresh = vm::load, modifier = Modifier.fillMaxSize()) {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
                if (s.loading) item { SkeletonCards(3) }
                else if (kind == "offers") {
                    if (s.offers.isEmpty()) item { EmptyState("No offers right now", "When shops post discounts, they'll show here until they end.", icon = LineIcons.Store) }
                    items(s.offers, key = { it.id }) { o -> OfferCard(o, onClick = { onOpenBusiness(o.businessId) }, wide = true) }
                } else {
                    val list = if (kind == "restaurant") s.restaurants else s.shops
                    if (list.isEmpty()) item { EmptyState("Nothing here yet", "Businesses added by islanders will show here.", icon = LineIcons.Store) }
                    items(list, key = { it.id }) { b -> BusinessRow(b) { onOpenBusiness(b.id) } }
                }
            }
        }
    }
}

@Composable
fun BusinessRow(b: Business, badge: Int = 0, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().pressScale(0.98f).islandCard(elevation = 6.dp).background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MarketPhoto(b.cover, b.type, Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)), iconSize = 24)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(b.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (b.verified) { Spacer(Modifier.width(4.dp)); VerifiedTick() }
            }
            Text(listOfNotNull(b.type.label, b.village).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(2.dp))
            OpenChip(b.isOpen())
        }
        if (badge > 0) Text(
            "$badge new", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary).padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}


@Composable
private fun QuickTile(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tone: androidx.compose.ui.graphics.Color, modifier: Modifier, onClick: () -> Unit) {
    val c = with(com.minicoy.connect.ui.theme.LocalDarkTheme.current) { if (this) androidx.compose.ui.graphics.lerp(tone, androidx.compose.ui.graphics.Color.White, 0.35f) else tone }
    Column(
        modifier.pressScale(0.95f).islandCard(elevation = 6.dp).background(MaterialTheme.colorScheme.surface).clickable(onClick = onClick).padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(c.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = c) }
        Spacer(Modifier.height(8.dp))
        // Two lines and centred so "Today's catch" fits narrow phones and large text sizes.
        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
