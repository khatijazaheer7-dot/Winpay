package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AppConfig
import com.example.data.model.OrderPackageCatalog
import com.example.data.model.OrderPackageTier
import com.example.data.model.OrderRecord
import com.example.data.model.UserProfile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.WinPayStatusChip
import com.example.util.SecurityUtils

@Composable
fun OrdersScreen(
  profile: UserProfile,
  appConfig: AppConfig,
  orders: List<OrderRecord>,
  isBusy: Boolean,
  onBuyPackage: (OrderPackageTier) -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedTab by remember { mutableIntStateOf(0) }
  var confirmTier by remember { mutableStateOf<OrderPackageTier?>(null) }

  val isRealActive = appConfig.isRealMoneyActive()
  val spendable = if (isRealActive) profile.realAvailableBalance else (profile.demoAvailableBalance + profile.demoBonusBalance)

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 600.dp).fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Text(
          text = "Order Packages",
          style = MaterialTheme.typography.headlineMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
          text = "Spendable ${if (isRealActive) "Real-Money" else "Demo"} Balance: ${SecurityUtils.formatInr(spendable)}",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
        )
      }

      item {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          listOf("Buy Packages (7)", "Order History (${orders.size})").forEachIndexed { idx, label ->
            SegmentedButton(
              selected = selectedTab == idx,
              onClick = { selectedTab = idx },
              shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
              modifier = Modifier.testTag("orders_tab_$idx"),
            ) {
              Text(label, maxLines = 1)
            }
          }
        }
      }

      // Funding & Compliance Disclosure Card
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.25f)),
        ) {
          Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
          ) {
            Icon(
              imageVector = Icons.Filled.Info,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
              text =
                "Rewards are funded from available pool reserves (${SecurityUtils.formatInr(appConfig.rewardPoolBalance)}) in ${if (isRealActive) "Verified Real-Money" else "Demo Sandbox"} mode. WINPAY does not promise guaranteed returns.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
          }
        }
      }

      if (selectedTab == 0) {
        items(OrderPackageCatalog.tiers, key = { it.id }) { tier ->
          val canAfford = spendable >= tier.price
          Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(16.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Surface(
                  shape = MaterialTheme.shapes.small,
                  color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                  Text(
                    text = "${tier.tag.uppercase()} • ${if (isRealActive) "REAL MONEY" else "DEMO SANDBOX"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                  text = tier.title,
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                  text = "Order Price: ${SecurityUtils.formatInr(tier.price)}",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = "Reward: ${SecurityUtils.formatInr(tier.reward)}",
                  style = MaterialTheme.typography.titleLarge,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
              Spacer(Modifier.width(12.dp))
              Button(
                onClick = { confirmTier = tier },
                enabled = !isBusy && canAfford,
                modifier = Modifier.height(48.dp).testTag("buy_${tier.id}"),
              ) {
                Text(if (canAfford) "Buy" else "Low Bal")
              }
            }
          }
        }
      } else {
        if (orders.isEmpty()) {
          item {
            EmptyStateCard(
              icon = Icons.Filled.ShoppingBag,
              title = "No orders placed yet",
              description = "Select any order tier from ₹100 to ₹10,000 using your Demo balance.",
            )
          }
        } else {
          items(orders, key = { it.id }) { order ->
            Card(
              shape = MaterialTheme.shapes.medium,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "Order ${SecurityUtils.formatInr(order.packagePrice)} -> ${SecurityUtils.formatInr(order.rewardAmount)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = order.adminNote.ifBlank { order.backingSource },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Text(
                    text = "${order.balanceMode} • ${SecurityUtils.formatTimestamp(order.createdAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Spacer(Modifier.width(10.dp))
                WinPayStatusChip(status = order.status)
              }
            }
          }
        }
      }
    }
  }

  confirmTier?.let { tier ->
    val fromAvail =
      if (isRealActive) tier.price else minOf(profile.demoAvailableBalance, tier.price)
    val fromBonus = if (isRealActive) 0L else (tier.price - fromAvail)
    AlertDialog(
      onDismissRequest = { confirmTier = null },
      title = { Text("Confirm ${tier.title}") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Order Price: ${SecurityUtils.formatInr(tier.price)} (${if (isRealActive) "Real Money" else "Demo Credits"})")
          Text("Expected Reward: ${SecurityUtils.formatInr(tier.reward)}")
          Text(
            "Deduction: ${SecurityUtils.formatInr(fromAvail)} Available" +
              if (fromBonus > 0L) " + ${SecurityUtils.formatInr(fromBonus)} Bonus" else "",
            style = MaterialTheme.typography.bodySmall,
          )
          Text(
            "Reward moves to ${if (isRealActive) "Real Pending" else "Demo Pending"} Balance until settled against available reward pool funds.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onBuyPackage(tier)
            confirmTier = null
          },
          modifier = Modifier.testTag("confirm_buy_order_button"),
        ) {
          Text(if (isRealActive) "Place Real Order" else "Place Demo Order")
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmTier = null }) { Text("Cancel") }
      },
    )
  }
}
