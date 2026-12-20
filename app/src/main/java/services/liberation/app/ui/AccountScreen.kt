package services.liberation.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import services.liberation.app.BuildConfig
import services.liberation.app.data.UserProfile
import services.liberation.app.ui.theme.ErrorRed
import services.liberation.app.ui.theme.SuccessGreen
import services.liberation.app.ui.theme.SurfaceDark
import services.liberation.app.ui.theme.TextSecondary

@Composable
fun AccountScreen(
    user: UserProfile,
    onSignOut: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Account", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(user.fullName.ifBlank { user.email }, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(user.email, color = TextSecondary, fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
                Text(
                    if (user.hasMfa) "2FA Protection: Active" else "2FA Protection: Not enabled",
                    color = if (user.hasMfa) SuccessGreen else TextSecondary,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(6.dp))
                Text("API Endpoint: ${BuildConfig.API_BASE_URL}", color = TextSecondary, fontSize = 12.sp)
                Text("App Version: ${BuildConfig.VERSION_NAME}", color = TextSecondary, fontSize = 12.sp)
            }
        }

        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onSignOut,
            colors = ButtonDefaults.buttonColors(containerColor = ErrorRed),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp),
        ) {
            Text("Sign Out", fontWeight = FontWeight.SemiBold)
        }
    }
}
