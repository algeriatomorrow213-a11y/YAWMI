package com.example.feature.tasks.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.time.DatePickerLocalDateMapper
import com.example.core.time.LocalClock
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.TaskEntity
import com.example.data.local.entity.TaskPriority
import com.example.data.local.entity.TaskRecurrenceEntity
import com.example.data.local.entity.TaskReminderEntity
import com.example.domain.task.TaskDomainResult
import com.example.domain.task.TaskInput
import com.example.domain.task.TaskRecurrenceInput
import com.example.domain.task.TaskReminderResult
import com.example.domain.task.TaskReminderUseCases
import com.example.domain.task.TaskRules
import com.example.domain.task.TaskUseCases
import com.example.domain.task.TaskValidationError
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

private enum class TimePickerTarget {
  START_TIME,
  END_TIME,
  CUSTOM_REMINDER,
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditorSheet(
  existingTask: TaskEntity?,
  categories: List<CategoryEntity>,
  taskUseCases: TaskUseCases,
  localClock: LocalClock,
  onManageCategoriesClick: () -> Unit,
  onSaved: (TaskEntity) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  initialScheduledDate: String? = null,
  taskReminderUseCases: TaskReminderUseCases? = null,
  onPartialSaveWarning: ((String) -> Unit)? = null,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val scope = rememberCoroutineScope()
  val context = LocalContext.current

  var persistedTask by remember(existingTask?.id) { mutableStateOf(existingTask) }
  val isEditMode = persistedTask != null

  var title by rememberSaveable(existingTask?.id) { mutableStateOf(existingTask?.title.orEmpty()) }
  var description by rememberSaveable(existingTask?.id) {
    mutableStateOf(existingTask?.description.orEmpty())
  }
  var scheduledDate by rememberSaveable(existingTask?.id, initialScheduledDate) {
    mutableStateOf(existingTask?.scheduledDate ?: initialScheduledDate.orEmpty())
  }
  var startTime by rememberSaveable(existingTask?.id) {
    mutableStateOf(existingTask?.startTime.orEmpty())
  }
  var endTime by rememberSaveable(existingTask?.id) {
    mutableStateOf(existingTask?.endTime.orEmpty())
  }
  var spansNextDay by rememberSaveable(existingTask?.id) {
    mutableStateOf(TaskRules.inferSpansNextDay(existingTask?.startTime, existingTask?.endTime))
  }
  var priority by rememberSaveable(existingTask?.id) {
    mutableStateOf(existingTask?.priority ?: TaskPriority.MEDIUM)
  }
  var selectedCategoryId by rememberSaveable(existingTask?.id) {
    mutableStateOf(existingTask?.categoryId)
  }
  var notes by rememberSaveable(existingTask?.id) { mutableStateOf(existingTask?.notes.orEmpty()) }

  var recurrenceExpanded by rememberSaveable(existingTask?.id) { mutableStateOf(false) }
  var remindersExpanded by rememberSaveable(existingTask?.id) { mutableStateOf(false) }
  var initialRecurrence by remember(existingTask?.id) {
    mutableStateOf<TaskRecurrenceEntity?>(null)
  }
  var recurrenceDraft by remember(existingTask?.id) { mutableStateOf(DraftRecurrenceState()) }
  var initialReminders by remember(existingTask?.id) {
    mutableStateOf<List<TaskReminderEntity>>(emptyList())
  }
  var reminderDrafts by remember(existingTask?.id) {
    mutableStateOf<List<DraftReminderItem>>(emptyList())
  }
  var nextDraftCounter by remember(existingTask?.id) { mutableIntStateOf(0) }

  LaunchedEffect(existingTask?.id, taskReminderUseCases) {
    val taskId = existingTask?.id ?: return@LaunchedEffect
    val loadedRecurrence = taskUseCases.getTaskRecurrence(taskId)
    initialRecurrence = loadedRecurrence
    if (loadedRecurrence != null) {
      recurrenceDraft =
        DraftRecurrenceState(
          enabled = true,
          frequency = loadedRecurrence.frequency,
          interval = loadedRecurrence.interval,
          daysOfWeekMask = loadedRecurrence.daysOfWeekMask,
          endDate = loadedRecurrence.endDate.orEmpty(),
        )
    }
    if (taskReminderUseCases != null) {
      val loadedReminders = taskReminderUseCases.getTaskReminders(taskId)
      initialReminders = loadedReminders
      reminderDrafts =
        loadedReminders.map { rem ->
          DraftReminderItem(
            localKey = "existing_${rem.id}",
            existingId = rem.id,
            offsetMinutes = if (rem.offsetMinutes > 0) rem.offsetMinutes else null,
            explicitTime = if (rem.offsetMinutes == 0) rem.triggerTime else null,
          )
        }
    }
  }

  var titleError by remember(existingTask?.id) { mutableStateOf<String?>(null) }
  var dateError by remember(existingTask?.id) { mutableStateOf<String?>(null) }
  var startTimeError by remember(existingTask?.id) { mutableStateOf<String?>(null) }
  var endTimeError by remember(existingTask?.id) { mutableStateOf<String?>(null) }
  var generalError by remember(existingTask?.id) { mutableStateOf<String?>(null) }
  var partialSaveWarning by remember(existingTask?.id) { mutableStateOf<String?>(null) }
  var isSaving by remember(existingTask?.id) { mutableStateOf(false) }

  var showStartDatePicker by remember(existingTask?.id) { mutableStateOf(false) }
  var showRecurrenceEndDatePicker by remember(existingTask?.id) { mutableStateOf(false) }
  var activeTimePickerTarget by remember(existingTask?.id) {
    mutableStateOf<TimePickerTarget?>(null)
  }

  if (showStartDatePicker) {
    val datePickerState =
      rememberDatePickerState(
        initialSelectedDateMillis =
          DatePickerLocalDateMapper.initialPickerMillis(
            existingIsoDate = scheduledDate,
            localClock = localClock,
          )
      )
    DatePickerDialog(
      onDismissRequest = { showStartDatePicker = false },
      confirmButton = {
        TextButton(
          onClick = {
            datePickerState.selectedDateMillis?.let { millis ->
              scheduledDate =
                DatePickerLocalDateMapper.pickerMillisToLocalDate(millis)
                  .format(DateTimeFormatter.ISO_LOCAL_DATE)
              dateError = null
            }
            showStartDatePicker = false
          }
        ) {
          Text(stringResource(R.string.action_confirm))
        }
      },
      dismissButton = {
        TextButton(onClick = { showStartDatePicker = false }) {
          Text(stringResource(R.string.action_cancel))
        }
      },
    ) {
      DatePicker(state = datePickerState)
    }
  }

  if (showRecurrenceEndDatePicker) {
    val datePickerState =
      rememberDatePickerState(
        initialSelectedDateMillis =
          DatePickerLocalDateMapper.initialPickerMillis(
            existingIsoDate = recurrenceDraft.endDate.ifBlank { scheduledDate },
            localClock = localClock,
          )
      )
    DatePickerDialog(
      onDismissRequest = { showRecurrenceEndDatePicker = false },
      confirmButton = {
        TextButton(
          onClick = {
            datePickerState.selectedDateMillis?.let { millis ->
              val picked =
                DatePickerLocalDateMapper.pickerMillisToLocalDate(millis)
                  .format(DateTimeFormatter.ISO_LOCAL_DATE)
              recurrenceDraft = recurrenceDraft.copy(endDate = picked)
            }
            showRecurrenceEndDatePicker = false
          }
        ) {
          Text(stringResource(R.string.action_confirm))
        }
      },
      dismissButton = {
        TextButton(onClick = { showRecurrenceEndDatePicker = false }) {
          Text(stringResource(R.string.action_cancel))
        }
      },
    ) {
      DatePicker(state = datePickerState)
    }
  }

  activeTimePickerTarget?.let { target ->
    val dialogTitle =
      when (target) {
        TimePickerTarget.START_TIME -> stringResource(R.string.task_time_picker_start_title)
        TimePickerTarget.END_TIME -> stringResource(R.string.task_time_picker_end_title)
        TimePickerTarget.CUSTOM_REMINDER ->
          stringResource(R.string.task_time_picker_reminder_title)
      }
    val initialTime =
      when (target) {
        TimePickerTarget.START_TIME ->
          TaskRules.parseStrictTime(startTime)
            ?: localClock.currentTime().withSecond(0).withNano(0)
        TimePickerTarget.END_TIME ->
          TaskRules.parseStrictTime(endTime)
            ?: TaskRules.parseStrictTime(startTime)?.plusHours(1)
            ?: LocalTime.of(10, 0)
        TimePickerTarget.CUSTOM_REMINDER ->
          TaskRules.parseStrictTime(startTime)
            ?: localClock.currentTime().withSecond(0).withNano(0)
      }

    YawmiTimePickerDialog(
      title = dialogTitle,
      initialTime = initialTime,
      onConfirm = { picked ->
        val formatted = TaskScheduleFormatters.formatTime(picked)
        when (target) {
          TimePickerTarget.START_TIME -> {
            startTime = formatted
            startTimeError = null
            endTimeError = null
            generalError = null
          }
          TimePickerTarget.END_TIME -> {
            endTime = formatted
            endTimeError = null
            generalError = null
          }
          TimePickerTarget.CUSTOM_REMINDER -> {
            nextDraftCounter += 1
            reminderDrafts =
              reminderDrafts +
                DraftReminderItem(
                  localKey = "draft_explicit_$nextDraftCounter",
                  explicitTime = formatted,
                )
          }
        }
        activeTimePickerTarget = null
      },
      onDismiss = { activeTimePickerTarget = null },
    )
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    modifier = modifier.testTag("task_editor_sheet"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text =
          if (!isEditMode) stringResource(R.string.task_editor_new_title)
          else stringResource(R.string.task_editor_edit_title),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag("task_editor_heading"),
      )

      OutlinedTextField(
        value = title,
        onValueChange = {
          title = it
          titleError = null
          generalError = null
        },
        label = { Text(stringResource(R.string.task_field_title_label)) },
        placeholder = { Text(stringResource(R.string.task_field_title_hint)) },
        singleLine = true,
        isError = titleError != null,
        supportingText =
          titleError?.let { msg -> { Text(msg, modifier = Modifier.testTag("task_title_error")) } },
        modifier = Modifier.fillMaxWidth().testTag("task_title_input"),
      )

      OutlinedTextField(
        value = description,
        onValueChange = { description = it },
        label = { Text(stringResource(R.string.task_field_description_label)) },
        maxLines = 3,
        modifier = Modifier.fillMaxWidth().testTag("task_description_input"),
      )

      TaskEditorScheduleSection(
        scheduledDate = scheduledDate,
        startTime = startTime,
        endTime = endTime,
        spansNextDay = spansNextDay,
        dateError = dateError,
        startTimeError = startTimeError,
        endTimeError = endTimeError,
        localClock = localClock,
        onSelectDate = { newDate ->
          scheduledDate = newDate
          dateError = null
          generalError = null
          if (newDate.isBlank()) {
            spansNextDay = false
          }
        },
        onOpenStartDatePicker = { showStartDatePicker = true },
        onOpenStartTimePicker = { activeTimePickerTarget = TimePickerTarget.START_TIME },
        onOpenEndTimePicker = { activeTimePickerTarget = TimePickerTarget.END_TIME },
        onClearStartTime = {
          startTime = ""
          startTimeError = null
          endTimeError = null
          spansNextDay = false
        },
        onClearEndTime = {
          endTime = ""
          endTimeError = null
          spansNextDay = false
        },
        onSpansNextDayChange = { checked ->
          spansNextDay = checked
          endTimeError = null
          dateError = null
          generalError = null
        },
      )

      Text(
        text = stringResource(R.string.task_field_priority_section),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        listOf(TaskPriority.HIGH, TaskPriority.MEDIUM, TaskPriority.LOW).forEach { option ->
          FilterChip(
            selected = priority == option,
            onClick = { priority = option },
            label = { Text(stringResource(option.labelRes())) },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
              ),
            modifier =
              Modifier.weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("task_priority_${option.name.lowercase()}"),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(R.string.task_field_category_section),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(
          onClick = onManageCategoriesClick,
          modifier =
            Modifier.minimumInteractiveComponentSize().testTag("task_manage_categories_btn"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Settings,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.size(4.dp))
          Text(stringResource(R.string.category_manage))
        }
      }

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        FilterChip(
          selected = selectedCategoryId == null,
          onClick = { selectedCategoryId = null },
          label = { Text(stringResource(R.string.category_none)) },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("task_category_none"),
        )
        categories.forEach { cat ->
          val dotColor = CategoryTokens.resolveColor(cat.colorToken)
          FilterChip(
            selected = selectedCategoryId == cat.id,
            onClick = { selectedCategoryId = cat.id },
            leadingIcon = {
              Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(dotColor))
            },
            label = { Text(cat.name) },
            modifier =
              Modifier.minimumInteractiveComponentSize().testTag("task_category_${cat.id}"),
          )
        }
      }

      TaskEditorRecurrenceSection(
        expanded = recurrenceExpanded,
        onToggleExpanded = { recurrenceExpanded = !recurrenceExpanded },
        draft = recurrenceDraft,
        onDraftChange = {
          recurrenceDraft = it
          partialSaveWarning = null
        },
        onOpenEndDatePicker = { showRecurrenceEndDatePicker = true },
        hasScheduledDate = scheduledDate.isNotBlank(),
      )

      if (taskReminderUseCases != null) {
        TaskEditorRemindersSection(
          expanded = remindersExpanded,
          onToggleExpanded = { remindersExpanded = !remindersExpanded },
          reminders = reminderDrafts,
          hasScheduledDate = scheduledDate.isNotBlank(),
          hasStartTime = startTime.isNotBlank(),
          onAddRelativeOffset = { offset ->
            val existingPreset =
              reminderDrafts.firstOrNull { it.offsetMinutes == offset && it.explicitTime == null }
            reminderDrafts =
              if (existingPreset != null) {
                reminderDrafts.filterNot { it.localKey == existingPreset.localKey }
              } else {
                nextDraftCounter += 1
                reminderDrafts +
                  DraftReminderItem(
                    localKey = "draft_rel_${offset}_$nextDraftCounter",
                    offsetMinutes = offset,
                  )
              }
            partialSaveWarning = null
          },
          onOpenCustomTimePicker = { activeTimePickerTarget = TimePickerTarget.CUSTOM_REMINDER },
          onRemoveReminder = { key ->
            reminderDrafts = reminderDrafts.filterNot { it.localKey == key }
            partialSaveWarning = null
          },
        )
      }

      OutlinedTextField(
        value = notes,
        onValueChange = { notes = it },
        label = { Text(stringResource(R.string.task_field_notes_label)) },
        maxLines = 3,
        modifier = Modifier.fillMaxWidth().testTag("task_notes_input"),
      )

      generalError?.let { msg ->
        Text(
          text = msg,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier.testTag("task_general_error"),
        )
      }

      partialSaveWarning?.let { warning ->
        Surface(
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.errorContainer,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
          modifier = Modifier.fillMaxWidth().testTag("task_partial_save_warning"),
        ) {
          Text(
            text = warning,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(10.dp),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onDismiss,
          modifier =
            Modifier.weight(1f).minimumInteractiveComponentSize().testTag("task_cancel_btn"),
        ) {
          Text(
            stringResource(
              if (partialSaveWarning != null) R.string.action_close else R.string.action_cancel
            )
          )
        }
        Button(
          enabled = !isSaving,
          onClick = {
            titleError = null
            dateError = null
            startTimeError = null
            endTimeError = null
            generalError = null
            partialSaveWarning = null
            isSaving = true

            scope.launch {
              try {
                val input =
                  TaskInput(
                    title = title,
                    description = description,
                    scheduledDate = scheduledDate,
                    startTime = startTime,
                    endTime = endTime,
                    spansNextDay = spansNextDay,
                    priority = priority,
                    categoryId = selectedCategoryId,
                    notes = notes,
                  )
                val targetTask = persistedTask
                val result =
                  if (targetTask == null) {
                    taskUseCases.createTask(input)
                  } else {
                    taskUseCases.updateTask(targetTask.id, input)
                  }
                when (result) {
                  is TaskDomainResult.Failure -> {
                    result.errors.forEach { err ->
                      val localized = err.toLocalizedMessage(context)
                      when (err) {
                        TaskValidationError.EmptyTitle -> titleError = localized
                        is TaskValidationError.InvalidScheduledDate,
                        TaskValidationError.NextDayRequiresScheduledDate -> dateError = localized
                        is TaskValidationError.InvalidStartTime -> startTimeError = localized
                        is TaskValidationError.InvalidEndTime,
                        TaskValidationError.EndTimeWithoutStartTime,
                        TaskValidationError.EndTimeBeforeStartTime,
                        TaskValidationError.EndTimeEqualsStartTime,
                        TaskValidationError.NextDayRequiresTimeWindow,
                        TaskValidationError.NextDayRequiresEndBeforeStart -> endTimeError = localized
                        is TaskValidationError.CategoryNotFound,
                        is TaskValidationError.TaskNotFound,
                        is TaskValidationError.InvalidStatusTransition,
                        is TaskValidationError.InvalidRecurrenceInterval,
                        is TaskValidationError.InvalidRecurrenceEndDate,
                        TaskValidationError.RecurrenceEndDateBeforeScheduledDate,
                        TaskValidationError.RecurrenceRequiresScheduledDate,
                        TaskValidationError.RecurrenceRequiresDaysMask -> generalError = localized
                      }
                    }
                  }
                  is TaskDomainResult.Success -> {
                    val savedTask = result.value
                    persistedTask = savedTask
                    val warnings = mutableListOf<String>()

                    if (recurrenceDraft.enabled) {
                      val recResult =
                        taskUseCases.saveTaskRecurrence(
                          taskId = savedTask.id,
                          input =
                            TaskRecurrenceInput(
                              frequency = recurrenceDraft.frequency,
                              interval = recurrenceDraft.interval,
                              daysOfWeekMask = recurrenceDraft.daysOfWeekMask,
                              endDate = recurrenceDraft.endDate.takeIf { it.isNotBlank() },
                            ),
                        )
                      when (recResult) {
                        is TaskDomainResult.Success -> initialRecurrence = recResult.value
                        is TaskDomainResult.Failure -> {
                          val errMsg = recResult.errors.first().toLocalizedMessage(context)
                          warnings += context.getString(R.string.task_partial_save_recurrence, errMsg)
                        }
                      }
                    } else if (initialRecurrence != null) {
                      taskUseCases.removeTaskRecurrence(savedTask.id)
                      initialRecurrence = null
                    }

                    if (taskReminderUseCases != null) {
                      val removedExisting =
                        initialReminders.filter { old ->
                          reminderDrafts.none { it.existingId == old.id }
                        }
                      removedExisting.forEach { old ->
                        taskReminderUseCases.deleteReminder(old.id)
                      }

                      val updatedDrafts = reminderDrafts.toMutableList()
                      var failedRemindersCount = 0
                      var firstReminderFailureMsg: String? = null

                      updatedDrafts.forEachIndexed { index, draft ->
                        if (draft.existingId == null) {
                          val remResult =
                            if (draft.explicitTime != null) {
                              taskReminderUseCases.createExplicitReminder(
                                taskId = savedTask.id,
                                triggerTime = draft.explicitTime,
                                triggerDate = savedTask.scheduledDate,
                              )
                            } else {
                              taskReminderUseCases.createRelativeReminder(
                                taskId = savedTask.id,
                                offsetMinutes = draft.offsetMinutes ?: 0,
                              )
                            }
                          when (remResult) {
                            is TaskReminderResult.Success -> {
                              updatedDrafts[index] = draft.copy(existingId = remResult.value.id)
                            }
                            is TaskReminderResult.Failure -> {
                              failedRemindersCount += 1
                              if (firstReminderFailureMsg == null) {
                                firstReminderFailureMsg =
                                  remResult.error.toLocalizedMessage(context)
                              }
                            }
                          }
                        }
                      }

                      reminderDrafts = updatedDrafts
                      initialReminders = taskReminderUseCases.getTaskReminders(savedTask.id)

                      if (failedRemindersCount > 0 && firstReminderFailureMsg != null) {
                        warnings +=
                          context.getString(
                            R.string.task_partial_save_reminders,
                            failedRemindersCount.toString(),
                            firstReminderFailureMsg!!,
                          )
                      }
                    }

                    if (warnings.isEmpty()) {
                      onSaved(savedTask)
                    } else {
                      val combinedWarning = warnings.joinToString("\n")
                      partialSaveWarning = combinedWarning
                      onPartialSaveWarning?.invoke(combinedWarning)
                    }
                  }
                }
              } finally {
                isSaving = false
              }
            }
          },
          modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("task_save_btn"),
        ) {
          Text(stringResource(R.string.action_save))
        }
      }
      Spacer(modifier = Modifier.height(12.dp))
    }
  }
}
