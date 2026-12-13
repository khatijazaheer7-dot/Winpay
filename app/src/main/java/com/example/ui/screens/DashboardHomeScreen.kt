package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AppConfig
import com.example.data.model.OrderPackageCatalog
import com.example.data.model.UserProfile
import com.example.data.model.WalletTransaction
import com.example.ui.components.BalanceMetricTile
import com.example.ui.components.DemoSandboxBanner
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.WinPayStatusChip
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.SkyInfo
import com.example.util.SecurityUtils

@Composable
fun DashboardHomeScreen(
  profile: UserProfile,
  appConfig: AppConfig,
  transactions: List<WalletTransaction>,
  onNavigateToDeposit: () -> Unit,
  onNavigateToWithdraw: () -> Unit,
  onNavigateToOrders: () -> Unit,
  onNavigateToReferral: () -> Unit,
  onOpenAdmin: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 600.dp).fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Top Header
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Welcome, ${profile.displayName.ifBlank { "Member" }}",
              style = MaterialTheme.typography.headlineSmall,
              color = MaterialTheme.colorScheme.onBackground,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = "ID: ${profile.customerCode}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
              )
              WinPayStatusChip(status = profile.accountStatus)
            }
          }
          FilledTonalButton(
            onClick = onOpenAdmin,
            modifier = Modifier.height(48.dp).testTag("home_admin_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.AdminPanelSettings,
              contentDescription = "Open Admin Dashboard",
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text("Admin")
          }
        }
      }

      // Demo vs Real Status Banner
      item {
        DemoSandboxBanner(appConfig = appConfig)
      }

      // Hero Wallet Card
      item {
        val isRealActive = appConfig.isRealMoneyActive()
        val primaryLabel = if (isRealActive) "REAL AVAILABLE BALANCE" else "DEMO AVAILABLE BALANCE"
        val primaryAmount = if (isRealActive) profile.realAvailableBalance else profile.demoAvailableBalance
        val secondaryLabel = if (isRealActive) "DEMO CREDITS" else "REAL MONEY"
        val secondaryAmount = if (isRealActive) profile.demoAvailableBalance else profile.realAvailableBalance

        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(MaterialTheme.shapes.extraLarge),
        ) {
          Image(
            painter = painterResource(id = R.drawable.winpay_hero_banner_1797175146000),
            contentDescription = null,
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.Crop,
          )
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .background(
                  Brush.linearGradient(
                    colors = listOf(Color(0xFF0B132B).copy(alpha = 0.88f), Color(0xFF141E3C).copy(alpha = 0.84f))
                  )
                )
                .padding(20.dp),
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column {
                  Text(
                    text = primaryLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldMint,
                  )
                  Text(
                    text = SecurityUtils.formatInr(primaryAmount),
                    style = MaterialTheme.typography.displaySmall,
                    color = Color.White,
                  )
                }
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = Color.White.copy(alpha = 0.08f),
                  border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    if (!isRealActive) {
                      Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "Real money locked",
                        tint = ChampagneGold,
                        modifier = Modifier.size(14.dp),
                      )
                      Spacer(Modifier.width(6.dp))
                    }
                    Column {
                      Text(
                        text = secondaryLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.7f),
                      )
                      Text(
                        text = SecurityUtils.formatInr(secondaryAmount),
                        style = MaterialTheme.typography.labelMedium,
                        color = ChampagneGold,
                      )
                    }
                  }
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Button(
                  onClick = onNavigateToDeposit,
                  modifier = Modifier.weight(1f).height(48.dp).testTag("home_deposit_button"),
                  colors =
                    ButtonDefaults.buttonColors(
                      containerColor = EmeraldMint,
                      contentColor = Color(0xFF0B132B),
                    ),
                ) {
                  Icon(Icons.Filled.ArrowDownward, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(if (isRealActive) "Add Money" else "Add Demo", maxLines = 1)
                }
                FilledTonalButton(
                  onClick = onNavigateToWithdraw,
                  modifier = Modifier.weight(1f).height(48.dp).testTag("home_withdraw_button"),
                ) {
                  Icon(Icons.Filled.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Withdraw", maxLines = 1)
                }
              }
            }
          }
        }
      }

      // Separated Pending & Bonus Tiles
      item {
        val isRealActive = appConfig.isRealMoneyActive()
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          BalanceMetricTile(
            label = if (isRealActive) "Real Pending" else "Demo Pending",
            amountText = SecurityUtils.formatInr(if (isRealActive) profile.realPendingBalance else profile.demoPendingBalance),
            icon = Icons.Filled.HourglassTop,
            accentColor = ChampagneGold,
            subtitle = "Active Orders",
            modifier = Modifier.weight(1f),
          )
          BalanceMetricTile(
            label = "Demo Bonus",
            amountText = SecurityUtils.formatInr(profile.demoBonusBalance),
            icon = Icons.Filled.CardGiftcard,
            accentColor = SkyInfo,
            subtitle = "Joining & Referrals",
            modifier = Modifier.weight(1f),
          )
        }
      }

      // Quick Actions Row
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          QuickActionChip(
            icon = Icons.Filled.ShoppingBag,
            label = "Order Tiers",
            onClick = onNavigateToOrders,
            modifier = Modifier.weight(1f).testTag("quick_orders_button"),
          )
          QuickActionChip(
            icon = Icons.Filled.CardGiftcard,
            label = "Refer ₹${appConfig.referralRewardAmount}",
            onClick = onNavigateToReferral,
            modifier = Modifier.weight(1f).testTag("quick_refer_button"),
          )
          QuickActionChip(
            icon = Icons.Filled.AccountBalanceWallet,
            label = "Full Ledger",
            onClick = onNavigateToDeposit,
            modifier = Modifier.weight(1f).testTag("quick_ledger_button"),
          )
        }
      }

      // Featured Order Tiers Preview
      item {
        SectionHeader(
          title = "Order Packages",
          trailing = {
            TextButton(onClick = onNavigateToOrders) { Text("View All 7") }
          },
        )
      }

      item {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          items(OrderPackageCatalog.tiers.take(4), key = { it.id }) { tier ->
            Card(
              onClick = onNavigateToOrders,
              shape = MaterialTheme.shapes.medium,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              modifier = Modifier.width(156.dp),
            ) {
              Column(modifier = Modifier.padding(14.dp)) {
                Text(
                  text = tier.tag.uppercase(),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.secondary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                  text = tier.title,
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                  text = "Pay ${SecurityUtils.formatInr(tier.price)}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = "Reward ${SecurityUtils.formatInr(tier.reward)}",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }
      }

      // Recent Ledger Preview
      item {
        SectionHeader(
          title = "Recent Ledger",
          trailing = {
            TextButton(onClick = onNavigateToDeposit) { Text("All History") }
          },
        )
      }

      if (transactions.isEmpty()) {
        item {
          EmptyStateCard(
            icon = Icons.AutoMirrored.Filled.ReceiptLong,
            title = "No transactions yet",
            description = "Your joining bonus, deposits, orders, and referral rewards will appear here.",
          )
        }
      } else {
        items(transactions.take(5), key = { it.id }) { tx ->
          TransactionLedgerRow(tx = tx)
        }
      }
    }
  }
}

@Composable
private fun QuickActionChip(
  icon: ImageVector,
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    onClick = onClick,
    modifier = modifier.height(68.dp),
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.fillMaxSize().padding(8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(20.dp),
      )
      Spacer(Modifier.height(4.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun TransactionLedgerRow(
  tx: WalletTransaction,
  modifier: Modifier = Modifier,
) {
  val isCredit = tx.direction == "CREDIT"
  val amountColor = if (isCredit) EmeraldMint else CrimsonError
  val prefix = if (isCredit) "+" else "-"

  Card(
    modifier = modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = tx.type.replace('_', ' '),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = tx.description,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
          text = "${tx.balanceBucket.replace('_', ' ')} • ${SecurityUtils.formatTimestamp(tx.createdAt)}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Spacer(Modifier.width(12.dp))
      Column(horizontalAlignment = Alignment.End) {
        Text(
          text = "$prefix${SecurityUtils.formatInr(tx.amount)}",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = amountColor,
        )
        Spacer(Modifier.height(4.dp))
        WinPayStatusChip(status = tx.status)
      }
    }
  }
}
