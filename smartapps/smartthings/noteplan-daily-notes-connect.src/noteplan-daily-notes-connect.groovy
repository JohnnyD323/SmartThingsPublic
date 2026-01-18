/**
 *  NotePlan Daily Notes (Connect)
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
 *  NotePlan Daily Notes Connector
 *
 *  This SmartApp provides integration with NotePlan for reading, editing, and creating daily notes.
 *  It enables automation workflows that can interact with your NotePlan daily notes.
 *
 *  Features:
 *  - Read daily notes content
 *  - Create new daily notes
 *  - Edit/update existing daily notes
 *  - Append content to daily notes
 *  - Query notes by date range
 *
 */

definition(
    name: "NotePlan Daily Notes (Connect)",
    namespace: "smartthings",
    author: "SmartThings Community",
    description: "Connect your NotePlan daily notes for reading, editing, and creating notes through SmartThings automation.",
    category: "Productivity",
    iconUrl: "https://s3.amazonaws.com/smartapp-icons/Partner/noteplan-icon.png",
    iconX2Url: "https://s3.amazonaws.com/smartapp-icons/Partner/noteplan-icon@2x.png",
    iconX3Url: "https://s3.amazonaws.com/smartapp-icons/Partner/noteplan-icon@3x.png",
    singleInstance: true
) {
    appSetting "clientId"
    appSetting "clientSecret"
}

preferences {
    page(name: "mainPage", title: "NotePlan Connection", install: true, uninstall: true)
    page(name: "authPage", title: "NotePlan Authentication")
    page(name: "settingsPage", title: "NotePlan Settings")
    page(name: "notePage", title: "Daily Note Actions")
}

mappings {
    path("/oauth/initialize") { action: [GET: "oauthInitialize"] }
    path("/oauth/callback") { action: [GET: "oauthCallback"] }
    path("/webhook") { action: [POST: "webhookHandler"] }
    path("/note/:date") { action: [GET: "getNoteByDate", POST: "createOrUpdateNote"] }
    path("/note/today") { action: [GET: "getTodayNote", POST: "updateTodayNote"] }
}

// ==================== Preferences Pages ====================

def mainPage() {
    dynamicPage(name: "mainPage", title: "NotePlan Daily Notes", install: true, uninstall: true) {
        if (!atomicState.accessToken) {
            section("Authentication Required") {
                paragraph "Connect your NotePlan account to enable daily notes integration."
                href "authPage", title: "Connect to NotePlan", description: "Tap to authenticate with NotePlan"
            }
        } else {
            section("Connection Status") {
                paragraph "Connected to NotePlan as: ${atomicState.userEmail ?: 'Unknown'}"
                href "authPage", title: "Re-authenticate", description: "Tap to reconnect your NotePlan account"
            }
            section("Daily Note Actions") {
                href "notePage", title: "Manage Daily Notes", description: "Read, create, or edit daily notes"
            }
            section("Settings") {
                href "settingsPage", title: "Configure Settings", description: "Set up preferences and defaults"
            }
            section("Quick Actions") {
                input "enableAutoSync", "bool", title: "Enable automatic sync", defaultValue: true
                input "syncInterval", "enum", title: "Sync interval", options: ["5 minutes", "15 minutes", "30 minutes", "1 hour"], defaultValue: "15 minutes"
            }
        }
    }
}

def authPage() {
    dynamicPage(name: "authPage", title: "NotePlan Authentication", nextPage: "mainPage") {
        section("Connect Your Account") {
            paragraph "Enter your NotePlan API credentials to connect your account."
            input "apiKey", "text", title: "API Key", required: true, description: "Your NotePlan API key"
            input "apiSecret", "password", title: "API Secret", required: true, description: "Your NotePlan API secret"
        }
        section("Alternative: OAuth Authentication") {
            paragraph "Or use OAuth to securely connect your NotePlan account."
            href url: buildOAuthUrl(), style: "external", title: "Connect via OAuth", description: "Tap to authenticate with NotePlan"
        }
    }
}

def settingsPage() {
    dynamicPage(name: "settingsPage", title: "NotePlan Settings", nextPage: "mainPage") {
        section("Default Note Settings") {
            input "defaultTemplate", "text", title: "Default daily note template", required: false,
                  description: "Template for new daily notes (supports markdown)"
            input "appendMode", "bool", title: "Append mode (add to existing content)", defaultValue: true
            input "includeTimestamp", "bool", title: "Include timestamp when adding content", defaultValue: true
        }
        section("Date Format") {
            input "dateFormat", "enum", title: "Date format for notes",
                  options: ["yyyy-MM-dd", "MM-dd-yyyy", "dd-MM-yyyy", "yyyyMMdd"],
                  defaultValue: "yyyy-MM-dd"
        }
        section("Notifications") {
            input "enableNotifications", "bool", title: "Enable notifications", defaultValue: true
            input "notifyOnCreate", "bool", title: "Notify when notes are created", defaultValue: false
            input "notifyOnUpdate", "bool", title: "Notify when notes are updated", defaultValue: false
        }
    }
}

def notePage() {
    dynamicPage(name: "notePage", title: "Daily Note Actions", nextPage: "mainPage") {
        section("View Notes") {
            input "viewDate", "text", title: "Date (YYYY-MM-DD)", required: false,
                  description: "Leave blank for today's note"
            paragraph "Current note preview will appear after saving."
        }
        section("Create/Edit Note") {
            input "noteContent", "textarea", title: "Note content", required: false,
                  description: "Enter content for the daily note"
            input "noteAction", "enum", title: "Action",
                  options: ["create": "Create new note", "append": "Append to existing", "replace": "Replace content"],
                  defaultValue: "append"
        }
        if (atomicState.lastNoteContent) {
            section("Last Retrieved Note") {
                paragraph atomicState.lastNoteContent
            }
        }
    }
}

// ==================== OAuth Methods ====================

def buildOAuthUrl() {
    def oauthParams = [
        client_id: appSettings.clientId ?: settings.apiKey,
        redirect_uri: getCallbackUrl(),
        response_type: "code",
        scope: "notes:read notes:write notes:create",
        state: UUID.randomUUID().toString()
    ]
    atomicState.oauthState = oauthParams.state

    def baseUrl = getNotePlanApiBase()
    return "${baseUrl}/oauth/authorize?" + toQueryString(oauthParams)
}

def oauthInitialize() {
    log.debug "OAuth initialization requested"
    def redirectUrl = buildOAuthUrl()
    redirect(location: redirectUrl)
}

def oauthCallback() {
    log.debug "OAuth callback received with params: ${params}"

    if (params.error) {
        log.error "OAuth error: ${params.error_description ?: params.error}"
        return renderError("Authentication failed: ${params.error_description ?: params.error}")
    }

    if (params.state != atomicState.oauthState) {
        log.error "OAuth state mismatch"
        return renderError("Authentication failed: Invalid state parameter")
    }

    def code = params.code
    if (!code) {
        log.error "No authorization code received"
        return renderError("Authentication failed: No authorization code")
    }

    try {
        def tokenResponse = exchangeCodeForTokens(code)
        if (tokenResponse) {
            atomicState.accessToken = tokenResponse.access_token
            atomicState.refreshToken = tokenResponse.refresh_token
            atomicState.tokenExpiry = now() + (tokenResponse.expires_in * 1000)

            // Fetch user info
            fetchUserInfo()

            return renderSuccess("Successfully connected to NotePlan!")
        }
    } catch (e) {
        log.error "Token exchange failed: ${e.message}"
        return renderError("Authentication failed: ${e.message}")
    }
}

def exchangeCodeForTokens(code) {
    def params = [
        uri: "${getNotePlanApiBase()}/oauth/token",
        body: [
            grant_type: "authorization_code",
            code: code,
            client_id: appSettings.clientId ?: settings.apiKey,
            client_secret: appSettings.clientSecret ?: settings.apiSecret,
            redirect_uri: getCallbackUrl()
        ]
    ]

    def result = null
    httpPost(params) { resp ->
        if (resp.status == 200) {
            result = resp.data
        }
    }
    return result
}

def refreshAccessToken() {
    log.debug "Refreshing access token"

    if (!atomicState.refreshToken) {
        log.error "No refresh token available"
        return false
    }

    def params = [
        uri: "${getNotePlanApiBase()}/oauth/token",
        body: [
            grant_type: "refresh_token",
            refresh_token: atomicState.refreshToken,
            client_id: appSettings.clientId ?: settings.apiKey,
            client_secret: appSettings.clientSecret ?: settings.apiSecret
        ]
    ]

    try {
        httpPost(params) { resp ->
            if (resp.status == 200) {
                atomicState.accessToken = resp.data.access_token
                if (resp.data.refresh_token) {
                    atomicState.refreshToken = resp.data.refresh_token
                }
                atomicState.tokenExpiry = now() + (resp.data.expires_in * 1000)
                return true
            }
        }
    } catch (e) {
        log.error "Token refresh failed: ${e.message}"
        atomicState.accessToken = null
        return false
    }
    return false
}

// ==================== Daily Notes API Methods ====================

/**
 * Read a daily note by date
 * @param date The date in configured format (default: yyyy-MM-dd)
 * @return Map containing note content and metadata
 */
def readDailyNote(date = null) {
    def noteDate = date ?: getTodayDate()
    log.debug "Reading daily note for date: ${noteDate}"

    ensureValidToken()

    def params = [
        uri: "${getNotePlanApiBase()}/api/v1/notes/daily/${noteDate}",
        headers: getAuthHeaders(),
        contentType: "application/json"
    ]

    def result = [success: false, content: null, metadata: null]

    try {
        httpGet(params) { resp ->
            if (resp.status == 200) {
                result.success = true
                result.content = resp.data.content
                result.metadata = [
                    date: resp.data.date,
                    created: resp.data.created_at,
                    modified: resp.data.modified_at,
                    wordCount: resp.data.word_count,
                    tasks: resp.data.tasks ?: []
                ]
                atomicState.lastNoteContent = resp.data.content
                log.info "Successfully read daily note for ${noteDate}"
            }
        }
    } catch (e) {
        log.error "Failed to read daily note: ${e.message}"
        result.error = e.message

        if (e.response?.status == 404) {
            result.error = "Note not found for date: ${noteDate}"
        } else if (e.response?.status == 401) {
            if (refreshAccessToken()) {
                return readDailyNote(date) // Retry after token refresh
            }
        }
    }

    return result
}

/**
 * Create a new daily note
 * @param date The date for the note (default: today)
 * @param content The markdown content for the note
 * @param template Optional template name to use
 * @return Map containing success status and created note info
 */
def createDailyNote(date = null, content = "", template = null) {
    def noteDate = date ?: getTodayDate()
    log.debug "Creating daily note for date: ${noteDate}"

    ensureValidToken()

    def noteContent = content
    if (!content && template) {
        noteContent = getTemplate(template)
    } else if (!content && settings.defaultTemplate) {
        noteContent = settings.defaultTemplate
    }

    // Add timestamp if enabled
    if (settings.includeTimestamp && noteContent) {
        def timestamp = new Date().format("HH:mm", location.timeZone)
        noteContent = "<!-- Created at ${timestamp} -->\n\n${noteContent}"
    }

    def params = [
        uri: "${getNotePlanApiBase()}/api/v1/notes/daily",
        headers: getAuthHeaders(),
        contentType: "application/json",
        body: [
            date: noteDate,
            content: noteContent,
            template: template
        ]
    ]

    def result = [success: false, note: null]

    try {
        httpPost(params) { resp ->
            if (resp.status == 201 || resp.status == 200) {
                result.success = true
                result.note = [
                    date: resp.data.date,
                    content: resp.data.content,
                    id: resp.data.id
                ]
                log.info "Successfully created daily note for ${noteDate}"

                if (settings.notifyOnCreate && settings.enableNotifications) {
                    sendPush("NotePlan: Daily note created for ${noteDate}")
                }
            }
        }
    } catch (e) {
        log.error "Failed to create daily note: ${e.message}"
        result.error = e.message

        if (e.response?.status == 409) {
            result.error = "Note already exists for date: ${noteDate}. Use editDailyNote to modify."
        } else if (e.response?.status == 401) {
            if (refreshAccessToken()) {
                return createDailyNote(date, content, template)
            }
        }
    }

    return result
}

/**
 * Edit/update an existing daily note
 * @param date The date of the note to edit (default: today)
 * @param content The new content
 * @param mode The edit mode: 'replace', 'append', 'prepend'
 * @return Map containing success status and updated note info
 */
def editDailyNote(date = null, content, mode = "append") {
    def noteDate = date ?: getTodayDate()
    log.debug "Editing daily note for date: ${noteDate} with mode: ${mode}"

    ensureValidToken()

    def finalContent = content

    // If appending or prepending, first read existing content
    if (mode == "append" || mode == "prepend") {
        def existing = readDailyNote(noteDate)
        if (existing.success && existing.content) {
            def timestamp = ""
            if (settings.includeTimestamp) {
                timestamp = "\n\n---\n_Added at ${new Date().format("HH:mm", location.timeZone)}_\n"
            }

            if (mode == "append") {
                finalContent = "${existing.content}${timestamp}\n${content}"
            } else {
                finalContent = "${content}${timestamp}\n${existing.content}"
            }
        } else if (!existing.success && existing.error?.contains("not found")) {
            // Note doesn't exist, create it instead
            return createDailyNote(noteDate, content)
        }
    }

    def params = [
        uri: "${getNotePlanApiBase()}/api/v1/notes/daily/${noteDate}",
        headers: getAuthHeaders(),
        contentType: "application/json",
        body: [
            content: finalContent
        ]
    ]

    def result = [success: false, note: null]

    try {
        httpPut(params) { resp ->
            if (resp.status == 200) {
                result.success = true
                result.note = [
                    date: resp.data.date,
                    content: resp.data.content,
                    modified: resp.data.modified_at
                ]
                atomicState.lastNoteContent = resp.data.content
                log.info "Successfully edited daily note for ${noteDate}"

                if (settings.notifyOnUpdate && settings.enableNotifications) {
                    sendPush("NotePlan: Daily note updated for ${noteDate}")
                }
            }
        }
    } catch (e) {
        log.error "Failed to edit daily note: ${e.message}"
        result.error = e.message

        if (e.response?.status == 404) {
            // Note doesn't exist, create it
            return createDailyNote(noteDate, content)
        } else if (e.response?.status == 401) {
            if (refreshAccessToken()) {
                return editDailyNote(date, content, mode)
            }
        }
    }

    return result
}

/**
 * Delete a daily note
 * @param date The date of the note to delete
 * @return Map containing success status
 */
def deleteDailyNote(date) {
    log.debug "Deleting daily note for date: ${date}"

    ensureValidToken()

    def params = [
        uri: "${getNotePlanApiBase()}/api/v1/notes/daily/${date}",
        headers: getAuthHeaders()
    ]

    def result = [success: false]

    try {
        httpDelete(params) { resp ->
            if (resp.status == 200 || resp.status == 204) {
                result.success = true
                log.info "Successfully deleted daily note for ${date}"
            }
        }
    } catch (e) {
        log.error "Failed to delete daily note: ${e.message}"
        result.error = e.message
    }

    return result
}

/**
 * List daily notes within a date range
 * @param startDate Start date (inclusive)
 * @param endDate End date (inclusive)
 * @return Map containing list of notes
 */
def listDailyNotes(startDate, endDate) {
    log.debug "Listing daily notes from ${startDate} to ${endDate}"

    ensureValidToken()

    def params = [
        uri: "${getNotePlanApiBase()}/api/v1/notes/daily",
        headers: getAuthHeaders(),
        query: [
            start_date: startDate,
            end_date: endDate
        ]
    ]

    def result = [success: false, notes: []]

    try {
        httpGet(params) { resp ->
            if (resp.status == 200) {
                result.success = true
                result.notes = resp.data.notes.collect { note ->
                    [
                        date: note.date,
                        preview: note.preview,
                        wordCount: note.word_count,
                        taskCount: note.task_count
                    ]
                }
                log.info "Found ${result.notes.size()} daily notes"
            }
        }
    } catch (e) {
        log.error "Failed to list daily notes: ${e.message}"
        result.error = e.message
    }

    return result
}

/**
 * Add a task to a daily note
 * @param date The date of the note
 * @param task The task text
 * @param priority Task priority (none, low, medium, high)
 * @return Map containing success status
 */
def addTaskToNote(date = null, task, priority = "none") {
    def noteDate = date ?: getTodayDate()

    def priorityMarker = ""
    switch(priority) {
        case "low": priorityMarker = "!"; break
        case "medium": priorityMarker = "!!"; break
        case "high": priorityMarker = "!!!"; break
    }

    def taskContent = "- [ ] ${priorityMarker} ${task}"

    return editDailyNote(noteDate, taskContent, "append")
}

/**
 * Search daily notes for content
 * @param query Search query
 * @param limit Maximum results to return
 * @return Map containing search results
 */
def searchDailyNotes(query, limit = 10) {
    log.debug "Searching daily notes for: ${query}"

    ensureValidToken()

    def params = [
        uri: "${getNotePlanApiBase()}/api/v1/notes/search",
        headers: getAuthHeaders(),
        query: [
            q: query,
            type: "daily",
            limit: limit
        ]
    ]

    def result = [success: false, results: []]

    try {
        httpGet(params) { resp ->
            if (resp.status == 200) {
                result.success = true
                result.results = resp.data.results
                log.info "Found ${result.results.size()} matching notes"
            }
        }
    } catch (e) {
        log.error "Search failed: ${e.message}"
        result.error = e.message
    }

    return result
}

// ==================== REST API Endpoints ====================

def getNoteByDate() {
    def date = params.date
    def result = readDailyNote(date)
    return render(contentType: "application/json", data: groovy.json.JsonOutput.toJson(result))
}

def createOrUpdateNote() {
    def date = params.date
    def content = request.JSON?.content
    def mode = request.JSON?.mode ?: "append"

    def result
    if (mode == "create") {
        result = createDailyNote(date, content)
    } else {
        result = editDailyNote(date, content, mode)
    }

    return render(contentType: "application/json", data: groovy.json.JsonOutput.toJson(result))
}

def getTodayNote() {
    def result = readDailyNote()
    return render(contentType: "application/json", data: groovy.json.JsonOutput.toJson(result))
}

def updateTodayNote() {
    def content = request.JSON?.content
    def mode = request.JSON?.mode ?: "append"
    def result = editDailyNote(null, content, mode)
    return render(contentType: "application/json", data: groovy.json.JsonOutput.toJson(result))
}

def webhookHandler() {
    log.debug "Webhook received: ${request.JSON}"

    def event = request.JSON
    if (event?.type == "note.updated" && event?.note_type == "daily") {
        // Handle external note updates
        atomicState.lastSyncTime = now()
        runIn(1, "syncNotes")
    }

    return render(contentType: "application/json", data: '{"status": "ok"}')
}

// ==================== Lifecycle Methods ====================

def installed() {
    log.debug "NotePlan Daily Notes Connector installed"
    initialize()
}

def updated() {
    log.debug "NotePlan Daily Notes Connector updated"
    unsubscribe()
    unschedule()
    initialize()
}

def uninstalled() {
    log.debug "NotePlan Daily Notes Connector uninstalled"
    // Clean up child devices if any
    getChildDevices().each { deleteChildDevice(it.deviceNetworkId) }
}

def initialize() {
    log.debug "Initializing NotePlan connector"

    // Set up automatic sync if enabled
    if (settings.enableAutoSync) {
        switch(settings.syncInterval) {
            case "5 minutes": runEvery5Minutes("syncNotes"); break
            case "15 minutes": runEvery15Minutes("syncNotes"); break
            case "30 minutes": runEvery30Minutes("syncNotes"); break
            case "1 hour": runEvery1Hour("syncNotes"); break
            default: runEvery15Minutes("syncNotes")
        }
    }

    // Create virtual device for today's note if needed
    createTodayNoteDevice()

    atomicState.lastSyncTime = now()
}

def syncNotes() {
    log.debug "Syncing notes..."
    def result = readDailyNote()
    if (result.success) {
        atomicState.lastSyncTime = now()
        atomicState.lastNoteContent = result.content

        // Update child device
        def todayDevice = getChildDevice("noteplan-today-${app.id}")
        if (todayDevice) {
            todayDevice.setNoteContent(result.content)
        }
    }
}

// ==================== Child Device Management ====================

def createTodayNoteDevice() {
    def deviceId = "noteplan-today-${app.id}"
    def existingDevice = getChildDevice(deviceId)

    if (!existingDevice) {
        try {
            def device = addChildDevice(
                "smartthings",
                "NotePlan Daily Note",
                deviceId,
                null,
                [
                    name: "Today's NotePlan Note",
                    label: "Today's Daily Note",
                    completedSetup: true
                ]
            )
            log.info "Created NotePlan device: ${device.displayName}"
        } catch (e) {
            log.error "Failed to create child device: ${e.message}"
        }
    }
}

// ==================== Helper Methods ====================

def getNotePlanApiBase() {
    return "https://api.noteplan.co"
}

def getCallbackUrl() {
    return getApiServerUrl() + "/api/smartapps/installations/${app.id}/oauth/callback"
}

def getAuthHeaders() {
    return [
        "Authorization": "Bearer ${atomicState.accessToken}",
        "Content-Type": "application/json",
        "Accept": "application/json",
        "User-Agent": "SmartThings-NotePlan-Connector/1.0"
    ]
}

def ensureValidToken() {
    if (!atomicState.accessToken) {
        log.warn "No access token available"
        return false
    }

    if (atomicState.tokenExpiry && now() >= atomicState.tokenExpiry - 60000) {
        return refreshAccessToken()
    }

    return true
}

def getTodayDate() {
    def format = settings.dateFormat ?: "yyyy-MM-dd"
    return new Date().format(format, location.timeZone)
}

def toQueryString(Map params) {
    return params.collect { k, v -> "${k}=${URLEncoder.encode(v.toString(), 'UTF-8')}" }.join("&")
}

def getTemplate(templateName) {
    def templates = [
        "default": """# ${getTodayDate()}

## Tasks
- [ ]

## Notes

## Journal
""",
        "minimal": """# ${getTodayDate()}

""",
        "detailed": """# ${getTodayDate()}

## Morning Routine
- [ ]

## Today's Goals
1.

## Meetings & Appointments

## Notes & Ideas

## Evening Reflection
- What went well?
- What could improve?

## Tomorrow's Priorities
"""
    ]

    return templates[templateName] ?: templates["default"]
}

def fetchUserInfo() {
    try {
        def params = [
            uri: "${getNotePlanApiBase()}/api/v1/user",
            headers: getAuthHeaders()
        ]

        httpGet(params) { resp ->
            if (resp.status == 200) {
                atomicState.userEmail = resp.data.email
                atomicState.userName = resp.data.name
            }
        }
    } catch (e) {
        log.error "Failed to fetch user info: ${e.message}"
    }
}

def renderSuccess(message) {
    render contentType: "text/html", data: """
        <!DOCTYPE html>
        <html>
        <head>
            <title>Success</title>
            <style>
                body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
                       display: flex; justify-content: center; align-items: center; height: 100vh;
                       background: linear-gradient(135deg, #667eea 0%, #764ba2 100%); margin: 0; }
                .card { background: white; padding: 40px; border-radius: 16px; text-align: center;
                        box-shadow: 0 10px 40px rgba(0,0,0,0.2); max-width: 400px; }
                .icon { font-size: 64px; margin-bottom: 20px; }
                h1 { color: #22c55e; margin: 0 0 10px; }
                p { color: #666; margin: 0; }
            </style>
        </head>
        <body>
            <div class="card">
                <div class="icon">✓</div>
                <h1>Connected!</h1>
                <p>${message}</p>
                <p style="margin-top: 20px; font-size: 14px;">You can close this window.</p>
            </div>
        </body>
        </html>
    """
}

def renderError(message) {
    render contentType: "text/html", data: """
        <!DOCTYPE html>
        <html>
        <head>
            <title>Error</title>
            <style>
                body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
                       display: flex; justify-content: center; align-items: center; height: 100vh;
                       background: linear-gradient(135deg, #ff6b6b 0%, #ee5a5a 100%); margin: 0; }
                .card { background: white; padding: 40px; border-radius: 16px; text-align: center;
                        box-shadow: 0 10px 40px rgba(0,0,0,0.2); max-width: 400px; }
                .icon { font-size: 64px; margin-bottom: 20px; }
                h1 { color: #ef4444; margin: 0 0 10px; }
                p { color: #666; margin: 0; }
            </style>
        </head>
        <body>
            <div class="card">
                <div class="icon">✕</div>
                <h1>Error</h1>
                <p>${message}</p>
                <p style="margin-top: 20px; font-size: 14px;">Please try again or contact support.</p>
            </div>
        </body>
        </html>
    """
}
