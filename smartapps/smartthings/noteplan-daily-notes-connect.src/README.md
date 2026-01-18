# NotePlan Daily Notes (Connect)

A SmartThings connector for integrating with NotePlan to read, edit, and create daily notes.

## Features

- **Read Daily Notes**: Retrieve content from any daily note by date
- **Create Daily Notes**: Create new daily notes with custom content or templates
- **Edit Daily Notes**: Update existing notes with append, prepend, or replace modes
- **Task Management**: Add tasks with priority levels to daily notes
- **Search**: Search across your daily notes
- **Auto-Sync**: Automatic synchronization with configurable intervals
- **Virtual Device**: Creates a SmartThings device for today's note

## Installation

### SmartApp Installation

1. Log in to the [SmartThings IDE](https://graph.api.smartthings.com)
2. Navigate to **My SmartApps**
3. Click **+ New SmartApp**
4. Select **From Code** tab
5. Paste the contents of `noteplan-daily-notes-connect.groovy`
6. Click **Create** then **Publish** → **For Me**

### Device Handler Installation

1. In SmartThings IDE, navigate to **My Device Handlers**
2. Click **+ Create New Device Handler**
3. Select **From Code** tab
4. Paste the contents from `devicetypes/smartthings/noteplan-daily-note.src/noteplan-daily-note.groovy`
5. Click **Create** then **Publish** → **For Me**

### Connect Your NotePlan Account

1. Open the SmartThings mobile app
2. Go to **Automations** → **SmartApps**
3. Tap **+ Add a SmartApp**
4. Find and select **NotePlan Daily Notes (Connect)**
5. Enter your NotePlan API credentials or authenticate via OAuth
6. Configure your preferences

## API Methods

The connector provides the following methods for use in automations:

### Reading Notes

```groovy
// Read today's note
def result = notePlanApp.readDailyNote()

// Read note for specific date
def result = notePlanApp.readDailyNote("2024-01-15")

// Result structure
// result.success - boolean
// result.content - string (markdown content)
// result.metadata - map with date, created, modified, wordCount, tasks
```

### Creating Notes

```groovy
// Create today's note with content
def result = notePlanApp.createDailyNote(null, "# My Note\n\nContent here")

// Create note for specific date with template
def result = notePlanApp.createDailyNote("2024-01-15", "", "detailed")

// Available templates: "default", "minimal", "detailed"
```

### Editing Notes

```groovy
// Append content to today's note
def result = notePlanApp.editDailyNote(null, "New content", "append")

// Replace content in specific note
def result = notePlanApp.editDailyNote("2024-01-15", "Replacement content", "replace")

// Prepend content
def result = notePlanApp.editDailyNote(null, "Header content", "prepend")
```

### Task Management

```groovy
// Add a simple task
notePlanApp.addTaskToNote(null, "Complete project review")

// Add task with priority (none, low, medium, high)
notePlanApp.addTaskToNote("2024-01-15", "Urgent meeting prep", "high")
```

### Searching Notes

```groovy
// Search daily notes
def results = notePlanApp.searchDailyNotes("project meeting", 10)
```

### Listing Notes

```groovy
// List notes in date range
def notes = notePlanApp.listDailyNotes("2024-01-01", "2024-01-31")
```

## REST API Endpoints

The connector exposes REST endpoints for external integrations:

| Endpoint | Method | Description |
|----------|--------|-------------|
| `/note/today` | GET | Get today's note |
| `/note/today` | POST | Update today's note |
| `/note/:date` | GET | Get note by date |
| `/note/:date` | POST | Create/update note by date |
| `/webhook` | POST | Receive NotePlan webhooks |

### Example REST Calls

```bash
# Get today's note
curl -X GET "https://graph.api.smartthings.com/api/smartapps/installations/{APP_ID}/note/today" \
  -H "Authorization: Bearer {ACCESS_TOKEN}"

# Update today's note
curl -X POST "https://graph.api.smartthings.com/api/smartapps/installations/{APP_ID}/note/today" \
  -H "Authorization: Bearer {ACCESS_TOKEN}" \
  -H "Content-Type: application/json" \
  -d '{"content": "New task added", "mode": "append"}'
```

## Device Attributes

The NotePlan Daily Note device provides these attributes:

| Attribute | Type | Description |
|-----------|------|-------------|
| `noteContent` | string | Full markdown content |
| `noteDate` | string | Date of the note |
| `wordCount` | number | Word count |
| `taskCount` | number | Number of incomplete tasks |
| `completedTaskCount` | number | Number of completed tasks |
| `preview` | string | Truncated preview of content |
| `noteStatus` | enum | synced, syncing, error, offline |
| `lastUpdated` | string | Last sync timestamp |

## Device Commands

| Command | Parameters | Description |
|---------|------------|-------------|
| `setNoteContent` | content (string) | Replace note content |
| `appendContent` | content (string) | Append to note |
| `prependContent` | content (string) | Prepend to note |
| `addTask` | task (string) | Add a task |
| `addTaskWithPriority` | task (string), priority (string) | Add task with priority |
| `clearNote` | none | Clear note content |
| `syncNote` | none | Sync with NotePlan |
| `setDate` | date (string) | Change note date |
| `refresh` | none | Refresh note data |

## Configuration Options

### SmartApp Settings

- **API Key**: Your NotePlan API key
- **API Secret**: Your NotePlan API secret
- **Auto Sync**: Enable/disable automatic synchronization
- **Sync Interval**: 5 min, 15 min, 30 min, or 1 hour
- **Default Template**: Template for new notes
- **Append Mode**: Default to appending content
- **Include Timestamp**: Add timestamps when appending
- **Date Format**: yyyy-MM-dd, MM-dd-yyyy, dd-MM-yyyy, yyyyMMdd
- **Notifications**: Enable push notifications for note changes

### Device Settings

- **Preview Length**: Max characters in preview (default: 100)
- **Show Task Stats**: Display task counts
- **Auto Refresh**: Enable device auto-refresh
- **Refresh Interval**: 1 min, 5 min, 15 min, 30 min

## Automation Examples

### Morning Briefing

```groovy
def morningBriefing() {
    def note = notePlanApp.readDailyNote()
    if (note.success) {
        def taskCount = note.metadata?.tasks?.size() ?: 0
        sendPush("Good morning! You have ${taskCount} tasks today.")
    }
}
```

### Log Device Events

```groovy
def motionHandler(evt) {
    def entry = "- ${new Date().format('HH:mm')} - Motion detected in ${evt.displayName}"
    notePlanApp.editDailyNote(null, entry, "append")
}
```

### Daily Summary

```groovy
def dailySummary() {
    def devices = getChildDevices()
    def summary = "## Evening Summary\n\n"
    summary += "- Lights turned on: ${state.lightsOnCount}\n"
    summary += "- Motion events: ${state.motionCount}\n"
    notePlanApp.editDailyNote(null, summary, "append")
}
```

## Troubleshooting

### Connection Issues

1. Verify your API credentials are correct
2. Check that your NotePlan subscription supports API access
3. Ensure the SmartThings hub has internet connectivity
4. Review the SmartApp logs in IDE for error messages

### Sync Problems

1. Check the `noteStatus` attribute on the device
2. Manually trigger a sync using the refresh command
3. Verify the date format matches your NotePlan settings
4. Check for API rate limiting

### Authentication Errors

1. Re-authenticate through the SmartApp settings
2. Check if your API token has expired
3. Verify OAuth redirect URLs are configured correctly

## Support

For issues and feature requests, please open an issue in the SmartThings Community GitHub repository.

## License

Licensed under the Apache License, Version 2.0. See LICENSE file for details.
