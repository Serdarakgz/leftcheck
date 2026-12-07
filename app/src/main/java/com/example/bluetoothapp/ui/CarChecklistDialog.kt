package com.example.bluetoothapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.bluetoothapp.ui.theme.ComicChecklistInset
import com.example.bluetoothapp.ui.theme.ComicGold
import com.example.bluetoothapp.ui.theme.ComicInkOutline
import com.example.bluetoothapp.ui.theme.ComicInnerBevel
import com.example.bluetoothapp.ui.theme.ComicPanelSurface
import com.example.bluetoothapp.ui.theme.ComicPaperWhite
import com.example.bluetoothapp.ui.theme.ComicSteelBlueGray
import com.example.bluetoothapp.ui.theme.OnComicGold

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CarChecklistDialog(
    deviceName: String,
    initialChecklist: String?,
    onDismiss: () -> Unit,
    onSave: (String?) -> Unit,
) {
    var checklistInput by rememberSaveable(deviceName, initialChecklist) {
        mutableStateOf(
            initialChecklist?.takeIf { it.isNotBlank() } ?: DEFAULT_CAR_CHECKLIST,
        )
    }

    BasicAlertDialog(onDismissRequest = onDismiss) {
        ComicPanelCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = ComicPanelSurface,
            borderColor = ComicInkOutline,
            cornerRadius = 20.dp,
            borderWidth = 2.dp,
            shadowOffset = 4.dp,
            innerBorderColor = ComicInnerBevel,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            ) {
                Text(
                    text = "CAR EXIT CHECKLIST",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = ComicGold,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Shown automatically after you leave $deviceName.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ComicSteelBlueGray,
                )

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = checklistInput,
                    onValueChange = { updated ->
                        if (updated.length <= MAX_CAR_CHECKLIST_LENGTH) {
                            checklistInput = updated
                        }
                    },
                    label = { Text(text = "Exit reminder items") },
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = ComicPaperWhite,
                        unfocusedTextColor = ComicPaperWhite,
                        focusedContainerColor = ComicChecklistInset,
                        unfocusedContainerColor = ComicChecklistInset,
                        focusedBorderColor = ComicGold,
                        unfocusedBorderColor = ComicInnerBevel,
                        focusedLabelColor = ComicGold,
                        unfocusedLabelColor = ComicSteelBlueGray,
                        cursorColor = ComicGold,
                    ),
                    supportingText = {
                        Text(
                            text = "${checklistInput.length} / $MAX_CAR_CHECKLIST_LENGTH",
                            color = ComicSteelBlueGray,
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(
                        onClick = { checklistInput = DEFAULT_CAR_CHECKLIST },
                    ) {
                        Text(
                            text = "Reset Default",
                            color = ComicSteelBlueGray,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text(
                                text = "Cancel",
                                color = ComicPaperWhite,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }

                        ComicActionButton(
                            onClick = {
                                val trimmed = checklistInput.trim()
                                val valueToPersist = trimmed.takeIf {
                                    it.isNotBlank() && (it != DEFAULT_CAR_CHECKLIST)
                                }
                                onSave(valueToPersist)
                            },
                            containerColor = ComicGold,
                            contentColor = OnComicGold,
                            cornerRadius = 12.dp,
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 9.dp),
                        ) {
                            Text(
                                text = "Save",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                    }
                }
            }
        }
    }
}
