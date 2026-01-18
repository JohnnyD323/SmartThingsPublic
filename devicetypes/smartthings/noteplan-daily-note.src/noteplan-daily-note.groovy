/**
 *  NotePlan Daily Note
 *
 *  Copyright 2024 SmartThings
 *
 *  Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 *  in compliance with the License. You may obtain a copy of the License at:
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software distributed under the License is distributed
 *  on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License
 *  for the specific language governing permissions and limitations under the License.
 *
 *  NotePlan Daily Note Device Type Handler
 *
 *  This device type represents a NotePlan daily note, allowing SmartThings automations
 *  to read, create, and update daily notes through the NotePlan connector.
 *
 */

metadata {
    definition (name: "NotePlan Daily Note", namespace: "smartthings", author: "SmartThings Community") {
        capability "Actuator"
        capability "Sensor"
        capability "Refresh"
        capability "Health Check"

        // Custom attributes
        attribute "noteContent", "string"
        attribute "noteDate", "string"
        attribute "wordCount", "number"
        attribute "taskCount", "number"
        attribute "completedTaskCount", "number"
        attribute "lastUpdated", "string"
        attribute "noteStatus", "enum", ["synced", "syncing", "error", "offline"]
        attribute "preview", "string"

        // Custom commands
        command "setNoteContent", ["string"]
        command "appendContent", ["string"]
        command "prependContent", ["string"]
        command "addTask", ["string"]
        command "addTaskWithPriority", ["string", "string"]
        command "clearNote"
        command "syncNote"
        command "setDate", ["string"]
    }

    simulator {
        // Simulator configuration for testing
        status "synced": "noteStatus: synced"
        status "syncing": "noteStatus: syncing"
        status "error": "noteStatus: error"

        reply "refresh": "noteContent: Sample note content"
    }

    preferences {
        input "maxPreviewLength", "number", title: "Preview length (characters)",
              description: "Maximum characters to show in preview", defaultValue: 100
        input "showTaskStats", "bool", title: "Show task statistics",
              description: "Display task counts in device view", defaultValue: true
        input "autoRefresh", "bool", title: "Auto-refresh",
              description: "Automatically refresh note content", defaultValue: true
        input "refreshInterval", "enum", title: "Refresh interval",
              options: ["1 minute", "5 minutes", "15 minutes", "30 minutes"],
              defaultValue: "5 minutes"
    }

    tiles(scale: 2) {
        // Main tile showing note preview
        multiAttributeTile(name: "noteTile", type: "generic", width: 6, height: 4) {
            tileAttribute("device.preview", key: "PRIMARY_CONTROL") {
                attributeState "default", label: '${currentValue}',
                    backgroundColor: "#00a0dc"
            }
            tileAttribute("device.lastUpdated", key: "SECONDARY_CONTROL") {
                attributeState "default", label: 'Updated: ${currentValue}'
            }
        }

        // Note date tile
        valueTile("noteDate", "device.noteDate", width: 2, height: 1, decoration: "flat") {
            state "default", label: '${currentValue}'
        }

        // Word count tile
        valueTile("wordCount", "device.wordCount", width: 2, height: 1, decoration: "flat") {
            state "default", label: '${currentValue} words'
        }

        // Task count tile
        valueTile("taskCount", "device.taskCount", width: 2, height: 1, decoration: "flat") {
            state "default", label: '${currentValue} tasks'
        }

        // Status tile
        valueTile("status", "device.noteStatus", width: 2, height: 1, decoration: "flat") {
            state "synced", label: 'Synced', backgroundColor: "#44b621"
            state "syncing", label: 'Syncing...', backgroundColor: "#f1d801"
            state "error", label: 'Error', backgroundColor: "#bc2323"
            state "offline", label: 'Offline', backgroundColor: "#cccccc"
        }

        // Refresh button
        standardTile("refresh", "device.refresh", width: 2, height: 2, decoration: "flat") {
            state "default", label: '', action: "refresh.refresh",
                icon: "st.secondary.refresh"
        }

        // Add task button
        standardTile("addTask", "device.addTask", width: 2, height: 2, decoration: "flat") {
            state "default", label: 'Add Task', action: "addTask",
                icon: "st.Office.office7"
        }

        // Sync button
        standardTile("sync", "device.sync", width: 2, height: 2, decoration: "flat") {
            state "default", label: 'Sync', action: "syncNote",
                icon: "st.secondary.refresh-icon"
        }

        main "noteTile"
        details(["noteTile", "noteDate", "wordCount", "taskCount", "status", "refresh", "addTask", "sync"])
    }
}

// ==================== Lifecycle Methods ====================

def installed() {
    log.debug "NotePlan Daily Note device installed"
    initialize()
}

def updated() {
    log.debug "NotePlan Daily Note device updated"
    unschedule()
    initialize()
}

def initialize() {
    log.debug "Initializing NotePlan Daily Note device"

    // Set initial values
    sendEvent(name: "noteStatus", value: "synced")
    sendEvent(name: "noteDate", value: getTodayDate())
    sendEvent(name: "wordCount", value: 0)
    sendEvent(name: "taskCount", value: 0)
    sendEvent(name: "completedTaskCount", value: 0)
    sendEvent(name: "preview", value: "No content yet")

    // Set up health check
    sendEvent(name: "DeviceWatch-DeviceStatus", value: "online")
    sendEvent(name: "healthStatus", value: "online")
    sendEvent(name: "DeviceWatch-Enroll", value: [protocol: "cloud", scheme: "untracked"].encodeAsJson(), displayed: false)

    // Set up auto-refresh if enabled
    if (settings.autoRefresh) {
        scheduleRefresh()
    }

    // Initial sync
    runIn(5, "syncNote")
}

def scheduleRefresh() {
    switch(settings.refreshInterval) {
        case "1 minute": runEvery1Minute("refresh"); break
        case "5 minutes": runEvery5Minutes("refresh"); break
        case "15 minutes": runEvery15Minutes("refresh"); break
        case "30 minutes": runEvery30Minutes("refresh"); break
        default: runEvery5Minutes("refresh")
    }
}

// ==================== Capability Commands ====================

def refresh() {
    log.debug "Refreshing NotePlan daily note"
    syncNote()
}

def ping() {
    log.debug "Health check ping"
    refresh()
}

// ==================== Custom Commands ====================

/**
 * Set the note content directly
 * @param content The markdown content to set
 */
def setNoteContent(String content) {
    log.debug "Setting note content: ${content?.take(50)}..."

    sendEvent(name: "noteStatus", value: "syncing")

    // Update local state
    sendEvent(name: "noteContent", value: content)
    updateDerivedAttributes(content)

    // Sync with parent SmartApp
    if (parent) {
        def result = parent.editDailyNote(device.currentValue("noteDate"), content, "replace")
        if (result.success) {
            sendEvent(name: "noteStatus", value: "synced")
            sendEvent(name: "lastUpdated", value: new Date().format("MMM d, h:mm a"))
        } else {
            sendEvent(name: "noteStatus", value: "error")
            log.error "Failed to sync note: ${result.error}"
        }
    }
}

/**
 * Append content to the existing note
 * @param content The content to append
 */
def appendContent(String content) {
    log.debug "Appending content: ${content?.take(50)}..."

    sendEvent(name: "noteStatus", value: "syncing")

    if (parent) {
        def result = parent.editDailyNote(device.currentValue("noteDate"), content, "append")
        if (result.success) {
            sendEvent(name: "noteContent", value: result.note?.content)
            updateDerivedAttributes(result.note?.content)
            sendEvent(name: "noteStatus", value: "synced")
            sendEvent(name: "lastUpdated", value: new Date().format("MMM d, h:mm a"))
        } else {
            sendEvent(name: "noteStatus", value: "error")
            log.error "Failed to append content: ${result.error}"
        }
    }
}

/**
 * Prepend content to the existing note
 * @param content The content to prepend
 */
def prependContent(String content) {
    log.debug "Prepending content: ${content?.take(50)}..."

    sendEvent(name: "noteStatus", value: "syncing")

    if (parent) {
        def result = parent.editDailyNote(device.currentValue("noteDate"), content, "prepend")
        if (result.success) {
            sendEvent(name: "noteContent", value: result.note?.content)
            updateDerivedAttributes(result.note?.content)
            sendEvent(name: "noteStatus", value: "synced")
            sendEvent(name: "lastUpdated", value: new Date().format("MMM d, h:mm a"))
        } else {
            sendEvent(name: "noteStatus", value: "error")
            log.error "Failed to prepend content: ${result.error}"
        }
    }
}

/**
 * Add a task to the note
 * @param taskText The task text
 */
def addTask(String taskText) {
    addTaskWithPriority(taskText, "none")
}

/**
 * Add a task with priority to the note
 * @param taskText The task text
 * @param priority Priority level (none, low, medium, high)
 */
def addTaskWithPriority(String taskText, String priority) {
    log.debug "Adding task: ${taskText} with priority: ${priority}"

    if (parent) {
        def result = parent.addTaskToNote(device.currentValue("noteDate"), taskText, priority)
        if (result.success) {
            syncNote()
        } else {
            sendEvent(name: "noteStatus", value: "error")
            log.error "Failed to add task: ${result.error}"
        }
    }
}

/**
 * Clear the note content
 */
def clearNote() {
    log.warn "Clearing note content"
    setNoteContent("")
}

/**
 * Sync note with NotePlan service
 */
def syncNote() {
    log.debug "Syncing note with NotePlan"

    sendEvent(name: "noteStatus", value: "syncing")

    if (parent) {
        def result = parent.readDailyNote(device.currentValue("noteDate"))
        if (result.success) {
            sendEvent(name: "noteContent", value: result.content)
            updateDerivedAttributes(result.content)

            if (result.metadata) {
                if (result.metadata.tasks) {
                    def completedCount = result.metadata.tasks.count { it.completed }
                    sendEvent(name: "completedTaskCount", value: completedCount)
                }
            }

            sendEvent(name: "noteStatus", value: "synced")
            sendEvent(name: "lastUpdated", value: new Date().format("MMM d, h:mm a"))
        } else if (result.error?.contains("not found")) {
            // Note doesn't exist yet
            sendEvent(name: "noteContent", value: "")
            sendEvent(name: "preview", value: "No note for today")
            sendEvent(name: "noteStatus", value: "synced")
        } else {
            sendEvent(name: "noteStatus", value: "error")
            log.error "Failed to sync note: ${result.error}"
        }
    } else {
        sendEvent(name: "noteStatus", value: "offline")
        log.warn "No parent SmartApp available"
    }
}

/**
 * Set the date for this note device
 * @param date Date string in configured format
 */
def setDate(String date) {
    log.debug "Setting note date to: ${date}"
    sendEvent(name: "noteDate", value: date)
    syncNote()
}

// ==================== Helper Methods ====================

def updateDerivedAttributes(String content) {
    if (!content) {
        sendEvent(name: "wordCount", value: 0)
        sendEvent(name: "taskCount", value: 0)
        sendEvent(name: "preview", value: "No content")
        return
    }

    // Calculate word count
    def words = content.trim().split(/\s+/)
    def wordCount = words.length
    sendEvent(name: "wordCount", value: wordCount)

    // Count tasks
    def taskPattern = /- \[ \]/
    def taskMatcher = content =~ taskPattern
    def taskCount = taskMatcher.count
    sendEvent(name: "taskCount", value: taskCount)

    // Count completed tasks
    def completedPattern = /- \[x\]/
    def completedMatcher = content =~ completedPattern
    def completedCount = completedMatcher.count
    sendEvent(name: "completedTaskCount", value: completedCount)

    // Generate preview
    def maxLength = settings.maxPreviewLength ?: 100
    def preview = content.replaceAll(/\n/, ' ').replaceAll(/\s+/, ' ').trim()
    if (preview.length() > maxLength) {
        preview = preview.take(maxLength) + "..."
    }
    sendEvent(name: "preview", value: preview)
}

def getTodayDate() {
    return new Date().format("yyyy-MM-dd")
}

// ==================== Parse Method ====================

def parse(String description) {
    log.debug "Parsing: ${description}"

    def result = []

    if (description?.startsWith("noteContent:")) {
        def content = description.substring(12)
        result << createEvent(name: "noteContent", value: content)
        updateDerivedAttributes(content)
    } else if (description?.startsWith("noteStatus:")) {
        def status = description.substring(11).trim()
        result << createEvent(name: "noteStatus", value: status)
    }

    return result
}
