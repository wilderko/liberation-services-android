package services.liberation.app.ui

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import services.liberation.app.data.ApiClient
import services.liberation.app.data.CatalogResponse
import services.liberation.app.ui.theme.AccentOrange
import services.liberation.app.ui.theme.ErrorRed
import services.liberation.app.ui.theme.SurfaceDark
import services.liberation.app.ui.theme.TextSecondary

@Composable
fun ServicesScreen(
    api: ApiClient,
    onOpenQrTab: () -> Unit,
) {
    val context = LocalContext.current
    var catalog by remember { mutableStateOf<CatalogResponse?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        try {
            catalog = api.getServices()
        } catch (exc: Exception) {
            error = exc.message ?: "Could not load services."
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Liberation.Services", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text("Paraguay utilities, banking & residency services", color = TextSecondary, fontSize = 13.sp)
        Spacer(Modifier.height(14.dp))

        if (catalog == null && error == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AccentOrange)
            }
            return
        }
        if (error != null) {
            Text(error!!, color = ErrorRed)
            return
        }

        val data = catalog!!
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(data.utilities) { util ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(util.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                            Text("${util.feePct}% fee", color = AccentOrange, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(util.description, color = TextSecondary, fontSize = 13.sp)
                        Spacer(Modifier.height(12.dp))
                        if (util.nativeSupported) {
                            Button(
                                onClick = onOpenQrTab,
                                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Open QR Scanner", fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(util.webUrl)))
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Open on liberation.services")
                            }
                        }
                    }
                }
            }

            items(data.services) { svc ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(svc.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                            Text("${svc.priceEur} ${svc.currency}", color = AccentOrange, fontWeight = FontWeight.Bold)
                        }
                        if (svc.description.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(svc.description, color = TextSecondary, fontSize = 13.sp, maxLines = 3)
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(svc.webUrl)))
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("View Details")
                        }
                    }
                }
            }
        }
    }
}
