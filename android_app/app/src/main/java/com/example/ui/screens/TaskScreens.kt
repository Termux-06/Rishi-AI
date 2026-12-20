package com.example.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.AgentTaskEntity
import com.example.data.local.entity.ScheduledActionEntity
import com.example.data.local.entity.TaskStepEntity
import com.example.data.model.DetectedLanguage
import com.example.data.model.StepStatus
import com.example.data.model.TaskDomain
import com.example.data.model.TaskOverallStatus
import com.example.ui.components.ApprovalActionButtons
import com.example.ui.components.LanguagePill
import com.example.ui.components.RishiCard
import com.example.ui.components.RishiTopBar
import com.example.ui.components.StepStatusBadge
import com.example.ui.theme.ApprovalAmber
import com.example.ui.theme.ApprovalAmberBg
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.ErrorCrimsonBg
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VerifiedEmeraldBg
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TaskExecutionScreen(
  task: AgentTaskEntity?,
  steps: List<TaskStepEntity>,
  onApproveStep: (stepId: Long, phone: String?, email: String?, body: String?) -> Unit,
  onSkipStep: (stepId: Long) -> Unit,
  onRetryStep: (stepId: Long) -> Unit,
  onOpenPermissions: () -> Unit,
  onBack: () -> Unit
) {
  com.example.ui.components.FuturisticBackdrop {
    Scaffold(
      containerColor = androidx.compose.ui.graphics.Color.Transparent,
      topBar = {
        RishiTopBar(
          title = "Task Execution",
          subtitle = task?.planSummary ?: "Loading plan...",
          onBack = onBack
        )
      }
    ) { innerPadding ->
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
        contentAlignment = Alignment.TopCenter
      ) {
        if (task == null) {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Task not found or deleted.", style = MaterialTheme.typography.bodyLarge)
          }
          return@Box
        }

        val doneCount = steps.count {
          it.status == StepStatus.VERIFIED.name ||
            it.status == StepStatus.USER_ASSISTED.name ||
            it.status == StepStatus.SKIPPED.name
        }
        val progress = if (steps.isEmpty()) 0f else doneCount.toFloat() / steps.size.toFloat()
        val lang = runCatching { DetectedLanguage.valueOf(task.detectedLanguage) }
          .getOrDefault(DetectedLanguage.ENGLISH)

        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
        // Overview Card
        item {
          RishiCard(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              LanguagePill(language = lang)
              Text(
                text = "Status: ${task.overallStatus.replace('_', ' ')}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
              )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(task.rawInstruction, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
              progress = { progress },
              modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(50))
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "$doneCount of ${steps.size} steps resolved",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (task.requiresInternet) {
              Spacer(modifier = Modifier.height(8.dp))
              Surface(shape = RoundedCornerShape(10.dp), color = ApprovalAmberBg) {
                Text(
                  text = "Note: Includes Web Agent step (requires Optional Web Research enabled in Settings).",
                  style = MaterialTheme.typography.bodySmall,
                  color = ApprovalAmber,
                  modifier = Modifier.padding(10.dp)
                )
              }
            }
          }
        }

        items(steps, key = { it.id }) { step ->
          val status = runCatching { StepStatus.valueOf(step.status) }.getOrDefault(StepStatus.PENDING)
          val domain = runCatching { TaskDomain.valueOf(step.domain) }.getOrDefault(TaskDomain.GENERAL)

          var editablePhone by remember(step.id, step.targetPhone) { mutableStateOf(step.targetPhone) }
          var editableEmail by remember(step.id, step.targetEmail) { mutableStateOf(step.targetEmail) }
          var editableBody by remember(step.id, step.messageBody) { mutableStateOf(step.messageBody) }

          RishiCard(modifier = Modifier.testTag("execution_step_card_${step.id}")) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = "STEP ${step.orderIndex + 1} • ${domain.label.uppercase(Locale.US)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
              )
              StepStatusBadge(status = status)
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(step.title, style = MaterialTheme.typography.titleMedium)

            if (step.targetDisplay.isNotBlank()) {
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = "Target: ${step.targetDisplay}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }

            if (status == StepStatus.NEEDS_APPROVAL) {
              Spacer(modifier = Modifier.height(10.dp))
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = ApprovalAmberBg.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(
                  modifier = Modifier.padding(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  Icon(Icons.Default.Security, contentDescription = "Approval needed", tint = ApprovalAmber)
                  Text(
                    "Sensitive action paused for your review. Confirm or edit details before executing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ApprovalAmber
                  )
                }
              }

              if (domain == TaskDomain.WHATSAPP || domain == TaskDomain.SMS || domain == TaskDomain.CALLS) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                  value = editablePhone,
                  onValueChange = { editablePhone = it },
                  label = { Text("Phone number (optional)") },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth()
                )
              }

              if (domain == TaskDomain.GMAIL) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                  value = editableEmail,
                  onValueChange = { editableEmail = it },
                  label = { Text("Recipient email") },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth()
                )
              }

              if (domain == TaskDomain.WHATSAPP || domain == TaskDomain.SMS || domain == TaskDomain.GMAIL) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                  value = editableBody,
                  onValueChange = { editableBody = it },
                  label = { Text("Message content") },
                  minLines = 2,
                  maxLines = 4,
                  modifier = Modifier.fillMaxWidth()
                )
              }

              Spacer(modifier = Modifier.height(12.dp))
              ApprovalActionButtons(
                onApprove = {
                  onApproveStep(
                    step.id,
                    editablePhone.ifBlank { null },
                    editableEmail.ifBlank { null },
                    editableBody.ifBlank { null }
                  )
                },
                onSkip = { onSkipStep(step.id) },
                approveTag = "approve_step_${step.id}",
                skipTag = "skip_step_${step.id}"
              )
            }

            if (step.verificationMessage.isNotBlank() &&
              (status == StepStatus.VERIFIED || status == StepStatus.USER_ASSISTED || status == StepStatus.SKIPPED)
            ) {
              Spacer(modifier = Modifier.height(10.dp))
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (status == StepStatus.VERIFIED) VerifiedEmeraldBg else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
              ) {
                Text(
                  text = step.verificationMessage,
                  style = MaterialTheme.typography.bodySmall,
                  color = if (status == StepStatus.VERIFIED) VerifiedEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(10.dp)
                )
              }
            }

            if (status == StepStatus.FAILED) {
              Spacer(modifier = Modifier.height(10.dp))
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = ErrorCrimsonBg,
                modifier = Modifier.fillMaxWidth()
              ) {
                Text(
                  text = step.errorReason.ifBlank { "Execution failed." },
                  style = MaterialTheme.typography.bodySmall,
                  color = ErrorCrimson,
                  modifier = Modifier.padding(10.dp)
                )
              }
              Spacer(modifier = Modifier.height(10.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                  onClick = { onRetryStep(step.id) },
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("retry_step_${step.id}"),
                  shape = RoundedCornerShape(12.dp)
                ) {
                  Icon(Icons.Default.Refresh, contentDescription = null)
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Retry")
                }
                if (step.requiredPermission.isNotBlank()) {
                  OutlinedButton(
                    onClick = onOpenPermissions,
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                  ) {
                    Text("Permissions")
                  }
                }
                OutlinedButton(
                  onClick = { onSkipStep(step.id) },
                  modifier = Modifier.height(48.dp),
                  shape = RoundedCornerShape(12.dp)
                ) {
                  Text("Skip")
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

@Composable
fun TaskHistoryScreen(
  tasks: List<AgentTaskEntity>,
  scheduledActions: List<ScheduledActionEntity> = emptyList(),
  onOpenTaskExecution: (Long) -> Unit,
  onRerunInstruction: (String) -> Unit,
  onCancelTask: (Long) -> Unit = {},
  onCancelScheduled: (Long) -> Unit = {},
  onDeleteTask: (Long) -> Unit,
  onClearAllHistory: () -> Unit
) {
  var selectedFilter by remember { mutableStateOf("ALL") }
  val activeScheduled = remember(scheduledActions) {
    scheduledActions.filter { it.status == "SCHEDULED" }
  }
  val filtered = remember(tasks, selectedFilter) {
    when (selectedFilter) {
      "SCHEDULED" -> tasks.filter { it.overallStatus == TaskOverallStatus.PLANNED.name }
      "RUNNING" -> tasks.filter {
        it.overallStatus == TaskOverallStatus.RUNNING.name ||
          it.overallStatus == TaskOverallStatus.AWAITING_APPROVAL.name
      }
      "COMPLETED" -> tasks.filter { it.overallStatus == TaskOverallStatus.COMPLETED.name }
      "FAILED" -> tasks.filter {
        it.overallStatus == TaskOverallStatus.FAILED.name ||
          it.overallStatus == TaskOverallStatus.PARTIAL.name
      }
      else -> tasks
    }
  }

  val fmt = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }

  com.example.ui.components.FuturisticBackdrop {
    Scaffold(
      containerColor = androidx.compose.ui.graphics.Color.Transparent,
      contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
      topBar = {
        RishiTopBar(
          title = "Tasks & Schedule",
          subtitle = "${tasks.size} task(s) • ${activeScheduled.size} scheduled",
          actions = {
            if (tasks.isNotEmpty()) {
              IconButton(
                onClick = onClearAllHistory,
                modifier = Modifier.testTag("history_clear_all_button")
              ) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Clear all task history")
              }
            }
          }
        )
      }
    ) { innerPadding ->
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
        contentAlignment = Alignment.TopCenter
      ) {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp)
        ) {
          LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            val filters = listOf(
              "ALL" to "All",
              "SCHEDULED" to "Scheduled",
              "RUNNING" to "Running",
              "COMPLETED" to "Completed",
              "FAILED" to "Failed"
            )
            items(filters) { (key, label) ->
              FilterChip(
                selected = selectedFilter == key,
                onClick = { selectedFilter = key },
                label = { Text(label) },
                modifier = Modifier.testTag("history_filter_$key")
              )
            }
          }

          if (filtered.isEmpty() && !(selectedFilter == "SCHEDULED" && activeScheduled.isNotEmpty())) {
            Box(
              modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
              contentAlignment = Alignment.Center
            ) {
              Text(
                "No tasks in this category yet.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          } else {
            LazyColumn(
              contentPadding = PaddingValues(16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
              if (selectedFilter == "SCHEDULED" || selectedFilter == "ALL") {
                items(activeScheduled, key = { "sched_${it.id}" }) { sched ->
                  RishiCard(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = "SCHEDULED • ${fmt.format(Date(sched.triggerAtMillis))}",
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(sched.title, style = MaterialTheme.typography.titleMedium)
                        if (sched.payloadText.isNotBlank()) {
                          Text(
                            sched.payloadText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                          )
                        }
                      }
                      OutlinedButton(
                        onClick = { onCancelScheduled(sched.id) },
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                      ) {
                        Text("Cancel")
                      }
                    }
                  }
                }
              }

              items(filtered, key = { it.id }) { task ->
                val lang = runCatching { DetectedLanguage.valueOf(task.detectedLanguage) }
                  .getOrDefault(DetectedLanguage.ENGLISH)
                val isPendingOrRunning = task.overallStatus == TaskOverallStatus.AWAITING_APPROVAL.name ||
                  task.overallStatus == TaskOverallStatus.RUNNING.name ||
                  task.overallStatus == TaskOverallStatus.PLANNED.name
                val isFailed = task.overallStatus == TaskOverallStatus.FAILED.name ||
                  task.overallStatus == TaskOverallStatus.PARTIAL.name

                RishiCard(
                  modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { onOpenTaskExecution(task.id) }
                    .testTag("history_task_${task.id}")
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                      LanguagePill(language = lang)
                      Text(
                        text = fmt.format(Date(task.createdAtMillis)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                      )
                    }
                    Text(
                      text = task.overallStatus.replace('_', ' '),
                      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                      color = if (isFailed) ErrorCrimson else MaterialTheme.colorScheme.primary
                    )
                  }
                  Spacer(modifier = Modifier.height(8.dp))
                  Text(
                    text = task.rawInstruction,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                  )
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = task.planSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                  Spacer(modifier = Modifier.height(10.dp))
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                      onClick = { onOpenTaskExecution(task.id) },
                      modifier = Modifier.height(48.dp),
                      shape = RoundedCornerShape(12.dp)
                    ) {
                      Text("Inspect")
                    }
                    if (isPendingOrRunning) {
                      OutlinedButton(
                        onClick = { onCancelTask(task.id) },
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                      ) {
                        Text("Cancel")
                      }
                    } else {
                      OutlinedButton(
                        onClick = { onRerunInstruction(task.rawInstruction) },
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                      ) {
                        Icon(Icons.Default.Replay, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isFailed) "Retry" else "Re-run")
                      }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(onClick = { onDeleteTask(task.id) }) {
                      Icon(Icons.Default.DeleteOutline, contentDescription = "Delete task")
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
}
