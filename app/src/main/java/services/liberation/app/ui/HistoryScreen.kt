package services.liberation.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import services.liberation.app.data.ApiClient
import services.liberation.app.data.ApiException
import services.liberation.app.data.BillPaymentItem
import services.liberation.app.data.OrderItem
import services.liberation.app.data.QrPaymentDto
import services.liberation.app.data.SetPaymentItem
import services.liberation.app.ui.theme.AccentOrange
import services.liberation.app.ui.theme.ErrorRed
import services.liberation.app.ui.theme.SuccessGreen
import services.liberation.app.ui.theme.SurfaceDark
import services.liberation.app.ui.theme.TextSecondary
import services.liberation.app.ui.theme.WarningYellow

@Composable
fun HistoryScreen(
    api: ApiClient,
    token: String,
    onOpenQrPayment: (QrPaymentDto) -> Unit,
    onAuthExpired: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var qrList by remember { mutableStateOf<List<QrPaymentDto>>(emptyList()) }
    var orderList by remember { mutableStateOf<List<OrderItem>>(emptyList()) }
    var billList by remember { mutableStateOf<List<BillPaymentItem>>(emptyList()) }
    var setList by remember { mutableStateOf<List<SetPaymentItem>>(emptyList()) }

    fun reload() {
        loading = true
        error = null
        scope.launch {
            try {
                qrList = api.listQrPayments(token)
                orderList = api.listOrders(token)
                billList = api.listBillPayments(token)
                setList = api.listSetPayments(token)
            } catch (exc: Exception) {
                if (exc is ApiException && exc.statusCode == 401) {
                    onAuthExpired()
                } else {
                    error = exc.message ?: "Failed to load history."
                }
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(Unit) { reload() }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Activity & Receipts", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = { reload() }) { Text("Refresh", color = AccentOrange) }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("QR Pay", "Orders", "Bills", "Taxes").forEachIndexed { idx, label ->
                FilterChip(
                    selected = tab == idx,
                    onClick = { tab = idx },
                    label = { Text(label) },
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AccentOrange)
            }
            return
        }

        if (!error.isNullOrBlank()) {
            Text(error!!, color = ErrorRed)
            return
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (tab) {
                0 -> {
                    if (qrList.isEmpty()) {
                        item { Text("No QR payments yet.", color = TextSecondary) }
                    } else {
                        items(qrList) { qp ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().clickable { onOpenQrPayment(qp) },
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(qp.merchantName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                        Text(qp.statusLabel, color = statusColor(qp.status), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    val cryptoLabel = if (qp.isZcash && !qp.amountZec.isNullOrBlank()) {
                                        "${qp.amountZec} ZEC"
                                    } else {
                                        "${qp.amountSats} sats"
                                    }
                                    Text("Gs. ${qp.pygAmount} • $cryptoLabel (${qp.totalEur} EUR)", color = TextSecondary, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
                1 -> {
                    if (orderList.isEmpty()) {
                        item { Text("No orders yet.", color = TextSecondary) }
                    } else {
                        items(orderList) { o ->
                            Card(colors = CardDefaults.cardColors(containerColor = SurfaceDark), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("#${o.id} ${o.serviceName}", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                        Text("${o.priceEur} EUR", color = AccentOrange, fontWeight = FontWeight.SemiBold)
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(o.statusLabel, color = TextSecondary, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
                2 -> {
                    if (billList.isEmpty()) {
                        item { Text("No Personal bill payments yet.", color = TextSecondary) }
                    } else {
                        items(billList) { b ->
                            Card(colors = CardDefaults.cardColors(containerColor = SurfaceDark), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${b.searchType} ${b.searchValue}", fontWeight = FontWeight.Bold)
                                        Text(b.statusLabel, color = statusColor(b.status), fontSize = 13.sp)
                                    }
                                    if (b.pygAmount != null) {
                                        Text("Gs. ${b.pygAmount} (${b.totalEur ?: "-"} EUR)", color = TextSecondary, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    if (setList.isEmpty()) {
                        item { Text("No SET tax payments yet.", color = TextSecondary) }
                    } else {
                        items(setList) { s ->
                            Card(colors = CardDefaults.cardColors(containerColor = SurfaceDark), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("RUC ${s.ruc}", fontWeight = FontWeight.Bold)
                                        Text(s.statusLabel, color = statusColor(s.status), fontSize = 13.sp)
                                    }
                                    if (s.obligationName.isNotBlank()) {
                                        Text(s.obligationName, color = TextSecondary, fontSize = 12.sp)
                                    }
                                    if (s.pygAmount != null) {
                                        Text("Gs. ${s.pygAmount} (${s.totalEur ?: "-"} EUR)", color = TextSecondary, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun statusColor(status: String): Color = when (status) {
    "paid", "bill_paid", "boleta_paid", "delivered" -> SuccessGreen
    "failed", "expired", "cancelled" -> ErrorRed
    "needs_check" -> WarningYellow
    else -> AccentOrange
}
