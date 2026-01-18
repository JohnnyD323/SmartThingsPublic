/**
 *  Claude Cowork + Granola AI (Connect)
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
 *  Claude Cowork + Granola AI Bridge Service Manager
 *
 *  Author: SmartThings
 *  Date: 2024-01-15
 *
 *  Integrates Claude Cowork AI collaboration platform with Granola AI meeting notes service.
 *  This bridge enables seamless workflow between AI-powered coworking sessions and intelligent
 *  meeting transcription, allowing automatic meeting note capture during Claude sessions,
 *  AI-enhanced meeting summaries, and synchronized workspace automation.
 *
 *  Features:
 *  - Auto-start Granola transcription when Claude Cowork meeting session begins
 *  - Sync meeting context between both platforms
 *  - Unified home automation for combined AI workspace
 *  - Cross-platform action items and follow-ups
 *  - Intelligent session state synchronization
 */

include 'localization'

definition(
    name: "Claude Cowork + Granola AI (Connect)",
    namespace: "smartthings",
    author: "SmartThings",
    description: "Bridge Claude Cowork and Granola AI for unified AI-powered workspace automation with intelligent meeting notes.",
    category: "SmartThings Labs",
    iconUrl: "https://s3.amazonaws.com/smartapp-icons/Partner/claude-granola.png",
    iconX2Url: "https://s3.amazonaws.com/smartapp-icons/Partner/claude-granola@2x.png",
    oauth: [displayName: "Claude + Granola", displayLink: "https://claude.ai"],
    singleInstance: true
) {
    appSetting "claudeClientId"
    appSetting "claudeClientSecret"
    appSetting "granolaClientId"
    appSetting "granolaClientSecret"
}

preferences {
    page(name: "mainPage", title: "Claude + Granola Bridge", content: "mainPage", install: false)
    page(name: "claudeAuthPage", title: "Claude Cowork", content: "claudeAuthPage", nextPage: "granolaAuthPage", install: false)
    page(name: "granolaAuthPage", title: "Granola AI", content: "granolaAuthPage", nextPage: "integrationPage", install: false)
    page(name: "integrationPage", title: "Integration Settings", content: "integrationPage", nextPage: "devicePage", install: false)
    page(name: "devicePage", title: "Device Configuration", content: "devicePage", install: true)
}

mappings {
    // Claude Cowork OAuth
    path("/claude/oauth/initialize") { action: [GET: "claudeOauthInitUrl"] }
    path("/claude/oauth/callback") { action: [GET: "claudeCallback"] }
    path("/claude/webhook") { action: [POST: "claudeWebhookHandler", GET: "claudeWebhookHandler"] }

    // Granola AI OAuth
    path("/granola/oauth/initialize") { action: [GET: "granolaOauthInitUrl"] }
    path("/granola/oauth/callback") { action: [GET: "granolaCallback"] }
    path("/granola/webhook") { action: [POST: "granolaWebhookHandler", GET: "granolaWebhookHandler"] }

    // Unified endpoints
    path("/session/start") { action: [POST: "unifiedSessionStart"] }
    path("/session/end") { action: [POST: "unifiedSessionEnd"] }
    path("/sync/status") { action: [GET: "getSyncStatus"] }
}

// ==================== Page Definitions ====================

def mainPage() {
    if (!atomicState.accessToken) {
        atomicState.accessToken = createAccessToken()
    }

    def claudeConnected = atomicState.claudeAuthToken ? true : false
    def granolaConnected = atomicState.granolaAuthToken ? true : false

    dynamicPage(name: "mainPage", title: "Claude + Granola Bridge", nextPage: "claudeAuthPage", uninstall: true) {
        section("Connection Status") {
            paragraph "Connect both services to enable the AI workspace bridge."

            def claudeStatus = claudeConnected ? "Connected" : "Not Connected"
            def granolaStatus = granolaConnected ? "Connected" : "Not Connected"

            paragraph "Claude Cowork: ${claudeStatus}"
            paragraph "Granola AI: ${granolaStatus}"
        }

        section("About This Integration") {
            paragraph "This bridge connects Claude Cowork's AI collaboration platform with Granola AI's meeting transcription service."
            paragraph "When connected, you can:"
            paragraph "- Auto-start meeting transcription during Claude sessions"
            paragraph "- Sync meeting context and notes between platforms"
            paragraph "- Automate your workspace based on combined AI insights"
            paragraph "- Get unified action items and follow-ups"
        }

        if (claudeConnected && granolaConnected) {
            section("Quick Actions") {
                href "integrationPage", title: "Configure Integration", description: "Set up how the services work together"
                href "devicePage", title: "Configure Devices", description: "Set up workspace automation"
            }
        }
    }
}

def claudeAuthPage() {
    log.debug "claudeAuthPage()"

    def description
    def connected = atomicState.claudeAuthToken ? true : false

    if (connected) {
        description = "Claude Cowork is connected."
    } else {
        description = "Click to connect to Claude Cowork"
    }

    def redirectUrl = buildClaudeRedirectUrl()

    dynamicPage(name: "claudeAuthPage", title: "Connect Claude Cowork", nextPage: "granolaAuthPage", uninstall: false) {
        section() {
            if (!connected) {
                paragraph "Tap below to log in to your Claude Cowork account."
                href url: redirectUrl, style: "embedded", required: true, title: "Claude Cowork", description: description
            } else {
                paragraph "Claude Cowork is connected!"
                paragraph "You can proceed to connect Granola AI."
            }
        }
    }
}

def granolaAuthPage() {
    log.debug "granolaAuthPage()"

    def description
    def connected = atomicState.granolaAuthToken ? true : false

    if (connected) {
        description = "Granola AI is connected."
    } else {
        description = "Click to connect to Granola AI"
    }

    def redirectUrl = buildGranolaRedirectUrl()

    dynamicPage(name: "granolaAuthPage", title: "Connect Granola AI", nextPage: "integrationPage", uninstall: false) {
        section() {
            if (!connected) {
                paragraph "Tap below to log in to your Granola AI account."
                href url: redirectUrl, style: "embedded", required: true, title: "Granola AI", description: description
            } else {
                paragraph "Granola AI is connected!"
                paragraph "Both services are now connected. Configure the integration next."
            }
        }
    }
}

def integrationPage() {
    dynamicPage(name: "integrationPage", title: "Integration Settings", nextPage: "devicePage", install: false) {
        section("Session Synchronization") {
            paragraph "Configure how Claude Cowork and Granola AI work together."

            input "autoStartTranscription", "bool", title: "Auto-start Granola transcription when Claude meeting session begins", defaultValue: true
            input "syncSessionContext", "bool", title: "Sync session context between platforms", defaultValue: true
            input "shareActionItems", "bool", title: "Share action items between Claude and Granola", defaultValue: true
        }

        section("Meeting Detection") {
            input "claudeTriggersMeeting", "bool", title: "Claude collaboration mode triggers Granola recording", defaultValue: true
            input "granolaTriggersFocus", "bool", title: "Granola meeting detection triggers Claude focus mode", defaultValue: true
            input "minParticipantsForMeeting", "number", title: "Minimum participants to trigger meeting mode", range: "1..10", defaultValue: 2
        }

        section("AI Enhancement") {
            input "enhanceSummaries", "bool", title: "Use Claude to enhance Granola meeting summaries", defaultValue: true
            input "generateFollowUps", "bool", title: "Auto-generate follow-up tasks from both platforms", defaultValue: true
            input "contextualReminders", "bool", title: "Enable contextual reminders based on AI analysis", defaultValue: true
        }

        section("Data Sharing") {
            input "shareTranscripts", "bool", title: "Share Granola transcripts with Claude for context", defaultValue: false
            input "shareChatHistory", "bool", title: "Share relevant Claude chat context with Granola", defaultValue: false
        }
    }
}

def devicePage() {
    dynamicPage(name: "devicePage", title: "Workspace Automation", install: true, uninstall: true) {
        section("AI Workspace Lighting") {
            paragraph "Configure lighting for different AI-assisted work modes."
            input "workspaceLights", "capability.switchLevel", title: "Workspace lights", multiple: true, required: false
            input "meetingLightLevel", "number", title: "Meeting mode light level (0-100)", range: "0..100", defaultValue: 70
            input "focusLightLevel", "number", title: "Focus mode light level (0-100)", range: "0..100", defaultValue: 40
            input "collaborationLightLevel", "number", title: "Collaboration mode light level (0-100)", range: "0..100", defaultValue: 85
        }

        section("Privacy & Do Not Disturb") {
            input "privacyIndicator", "capability.switch", title: "On-air/Privacy indicator", required: false
            input "dndDevices", "capability.switch", title: "Devices to disable during sessions", multiple: true, required: false
            input "autoLock", "capability.lock", title: "Auto-lock during meetings", required: false
        }

        section("Environment Control") {
            input "thermostat", "capability.thermostat", title: "Workspace thermostat", required: false
            input "meetingTemp", "number", title: "Meeting temperature (F)", range: "60..80", defaultValue: 70
            input "windowShades", "capability.windowShade", title: "Window shades for video calls", multiple: true, required: false
        }

        section("Audio & Announcements") {
            input "announcementSpeaker", "capability.speechSynthesis", title: "Announcement speaker", required: false
            input "announceSessionStart", "bool", title: "Announce session start", defaultValue: true
            input "announceSessionEnd", "bool", title: "Announce session end with summary", defaultValue: true
        }

        section("Notifications") {
            input "pushNotifications", "bool", title: "Enable push notifications", defaultValue: true
            input "notifyActionItems", "bool", title: "Notify on new action items", defaultValue: true
            input "notifySummary", "bool", title: "Notify when meeting summary is ready", defaultValue: true
        }
    }
}

// ==================== Claude Cowork OAuth ====================

def claudeOauthInitUrl() {
    log.debug "claudeOauthInitUrl"

    atomicState.claudeOauthState = UUID.randomUUID().toString()

    def oauthParams = [
        response_type: "code",
        scope: "cowork:read cowork:write sessions:read sessions:write",
        client_id: claudeClientId,
        state: atomicState.claudeOauthState,
        redirect_uri: claudeCallbackUrl
    ]

    redirect(location: "${claudeApiEndpoint}/oauth/authorize?${toQueryString(oauthParams)}")
}

def claudeCallback() {
    log.debug "claudeCallback()>> params: $params"

    def code = params.code
    def oauthState = params.state

    if (oauthState == atomicState.claudeOauthState) {
        def tokenParams = [
            grant_type: "authorization_code",
            code: code,
            client_id: claudeClientId,
            client_secret: claudeClientSecret,
            redirect_uri: claudeCallbackUrl
        ]

        try {
            httpPost(uri: "${claudeApiEndpoint}/oauth/token", body: tokenParams) { resp ->
                atomicState.claudeRefreshToken = resp.data.refresh_token
                atomicState.claudeAuthToken = resp.data.access_token
                atomicState.claudeTokenExpiry = now() + (resp.data.expires_in * 1000)
            }

            if (atomicState.claudeAuthToken) {
                registerClaudeWebhook()
                return renderConnectionSuccess("Claude Cowork")
            }
        } catch (e) {
            log.error "Error getting Claude access token: ${e}"
        }
    }

    return renderConnectionFailure("Claude Cowork")
}

// ==================== Granola AI OAuth ====================

def granolaOauthInitUrl() {
    log.debug "granolaOauthInitUrl"

    atomicState.granolaOauthState = UUID.randomUUID().toString()

    def oauthParams = [
        response_type: "code",
        scope: "meetings:read meetings:write transcripts:read webhooks:write",
        client_id: granolaClientId,
        state: atomicState.granolaOauthState,
        redirect_uri: granolaCallbackUrl
    ]

    redirect(location: "${granolaApiEndpoint}/oauth/authorize?${toQueryString(oauthParams)}")
}

def granolaCallback() {
    log.debug "granolaCallback()>> params: $params"

    def code = params.code
    def oauthState = params.state

    if (oauthState == atomicState.granolaOauthState) {
        def tokenParams = [
            grant_type: "authorization_code",
            code: code,
            client_id: granolaClientId,
            client_secret: granolaClientSecret,
            redirect_uri: granolaCallbackUrl
        ]

        try {
            httpPost(uri: "${granolaApiEndpoint}/oauth/token", body: tokenParams) { resp ->
                atomicState.granolaRefreshToken = resp.data.refresh_token
                atomicState.granolaAuthToken = resp.data.access_token
                atomicState.granolaTokenExpiry = now() + (resp.data.expires_in * 1000)
            }

            if (atomicState.granolaAuthToken) {
                registerGranolaWebhook()
                return renderConnectionSuccess("Granola AI")
            }
        } catch (e) {
            log.error "Error getting Granola access token: ${e}"
        }
    }

    return renderConnectionFailure("Granola AI")
}

// ==================== Webhook Registration ====================

def registerClaudeWebhook() {
    def webhookUrl = "${getApiServerUrl()}/api/smartapps/installations/${app.id}/claude/webhook?access_token=${atomicState.accessToken}"

    def params = [
        uri: claudeApiEndpoint,
        path: "/api/v1/webhooks",
        headers: ["Authorization": "Bearer ${atomicState.claudeAuthToken}", "Content-Type": "application/json"],
        body: [
            url: webhookUrl,
            events: ["session.start", "session.end", "focus.start", "focus.end", "collaboration.start", "collaboration.end"]
        ]
    ]

    try {
        httpPostJson(params) { resp ->
            atomicState.claudeWebhookId = resp.data.id
            log.debug "Claude webhook registered: ${resp.data.id}"
        }
    } catch (e) {
        log.error "Error registering Claude webhook: ${e}"
    }
}

def registerGranolaWebhook() {
    def webhookUrl = "${getApiServerUrl()}/api/smartapps/installations/${app.id}/granola/webhook?access_token=${atomicState.accessToken}"

    def params = [
        uri: granolaApiEndpoint,
        path: "/api/v1/webhooks",
        headers: ["Authorization": "Bearer ${atomicState.granolaAuthToken}", "Content-Type": "application/json"],
        body: [
            url: webhookUrl,
            events: ["meeting.started", "meeting.ended", "transcript.ready", "summary.ready", "action_items.extracted"]
        ]
    ]

    try {
        httpPostJson(params) { resp ->
            atomicState.granolaWebhookId = resp.data.id
            log.debug "Granola webhook registered: ${resp.data.id}"
        }
    } catch (e) {
        log.error "Error registering Granola webhook: ${e}"
    }
}

// ==================== Webhook Handlers ====================

def claudeWebhookHandler() {
    log.debug "Claude webhook received: ${params}"

    def eventType = params.event ?: request.JSON?.event
    def eventData = request.JSON?.data ?: params

    switch (eventType) {
        case "session.start":
            handleClaudeSessionStart(eventData)
            break
        case "session.end":
            handleClaudeSessionEnd(eventData)
            break
        case "focus.start":
            handleClaudeFocusStart(eventData)
            break
        case "focus.end":
            handleClaudeFocusEnd(eventData)
            break
        case "collaboration.start":
            handleClaudeCollaborationStart(eventData)
            break
        case "collaboration.end":
            handleClaudeCollaborationEnd(eventData)
            break
    }

    return [status: "ok"]
}

def granolaWebhookHandler() {
    log.debug "Granola webhook received: ${params}"

    def eventType = params.event ?: request.JSON?.event
    def eventData = request.JSON?.data ?: params

    switch (eventType) {
        case "meeting.started":
            handleGranolaMeetingStart(eventData)
            break
        case "meeting.ended":
            handleGranolaMeetingEnd(eventData)
            break
        case "transcript.ready":
            handleGranolaTranscriptReady(eventData)
            break
        case "summary.ready":
            handleGranolaSummaryReady(eventData)
            break
        case "action_items.extracted":
            handleGranolaActionItems(eventData)
            break
    }

    return [status: "ok"]
}

// ==================== Claude Event Handlers ====================

def handleClaudeSessionStart(data) {
    log.info "Claude session started: ${data}"

    atomicState.currentSession = [
        id: data.sessionId ?: UUID.randomUUID().toString(),
        source: "claude",
        startTime: now(),
        type: data.sessionType ?: "general"
    ]

    // Auto-start Granola transcription if enabled
    if (settings.autoStartTranscription && data.sessionType == "meeting") {
        startGranolaRecording(data)
    }

    // Activate workspace automation
    activateWorkspaceMode("session", data)

    notifySessionEvent("Claude Cowork session started", data)
}

def handleClaudeSessionEnd(data) {
    log.info "Claude session ended: ${data}"

    def session = atomicState.currentSession

    // Stop Granola recording if it was auto-started
    if (settings.autoStartTranscription && atomicState.granolaRecordingActive) {
        stopGranolaRecording(data)
    }

    // Deactivate workspace automation
    deactivateWorkspaceMode()

    // Generate combined summary if enabled
    if (settings.enhanceSummaries && session) {
        requestCombinedSummary(session)
    }

    atomicState.currentSession = null
    notifySessionEvent("Claude Cowork session ended", data)
}

def handleClaudeFocusStart(data) {
    log.info "Claude focus mode started"
    activateWorkspaceMode("focus", data)
}

def handleClaudeFocusEnd(data) {
    log.info "Claude focus mode ended"
    deactivateWorkspaceMode()
}

def handleClaudeCollaborationStart(data) {
    log.info "Claude collaboration mode started"

    // Start Granola recording for collaboration sessions
    if (settings.claudeTriggersMeeting) {
        def participants = data.participants?.size() ?: 1
        if (participants >= (settings.minParticipantsForMeeting ?: 2)) {
            startGranolaRecording(data)
        }
    }

    activateWorkspaceMode("collaboration", data)
}

def handleClaudeCollaborationEnd(data) {
    log.info "Claude collaboration mode ended"

    if (atomicState.granolaRecordingActive) {
        stopGranolaRecording(data)
    }

    deactivateWorkspaceMode()
}

// ==================== Granola Event Handlers ====================

def handleGranolaMeetingStart(data) {
    log.info "Granola meeting started: ${data}"

    atomicState.granolaRecordingActive = true
    atomicState.currentGranolaMeeting = [
        id: data.meetingId,
        title: data.title,
        startTime: now()
    ]

    // Trigger Claude focus mode if enabled
    if (settings.granolaTriggersFocus && !atomicState.currentSession) {
        triggerClaudeFocusMode(data)
    }

    activateWorkspaceMode("meeting", data)
    notifySessionEvent("Meeting started: ${data.title ?: 'Untitled'}", data)
}

def handleGranolaMeetingEnd(data) {
    log.info "Granola meeting ended: ${data}"

    atomicState.granolaRecordingActive = false

    def meeting = atomicState.currentGranolaMeeting
    if (meeting) {
        def duration = (now() - meeting.startTime) / 60000
        notifySessionEvent("Meeting ended after ${Math.round(duration)} minutes", data)
    }

    atomicState.currentGranolaMeeting = null
    deactivateWorkspaceMode()
}

def handleGranolaTranscriptReady(data) {
    log.info "Granola transcript ready: ${data.meetingId}"

    // Share transcript with Claude if enabled
    if (settings.shareTranscripts && atomicState.claudeAuthToken) {
        shareTranscriptWithClaude(data)
    }

    if (settings.pushNotifications) {
        sendPush("Meeting transcript is ready")
    }
}

def handleGranolaSummaryReady(data) {
    log.info "Granola summary ready: ${data}"

    // Enhance summary with Claude if enabled
    if (settings.enhanceSummaries && atomicState.claudeAuthToken) {
        enhanceSummaryWithClaude(data)
    } else if (settings.notifySummary && settings.pushNotifications) {
        def summary = data.summary ?: "Summary ready"
        def truncated = summary.length() > 200 ? summary.substring(0, 200) + "..." : summary
        sendPush("Meeting Summary: ${truncated}")
    }

    // Announce summary if speaker configured
    if (settings.announceSessionEnd && settings.announcementSpeaker) {
        settings.announcementSpeaker.speak("Your meeting summary is ready")
    }
}

def handleGranolaActionItems(data) {
    log.info "Granola action items: ${data}"

    def actionItems = data.actionItems ?: []

    // Share action items with Claude if enabled
    if (settings.shareActionItems && atomicState.claudeAuthToken) {
        shareActionItemsWithClaude(actionItems)
    }

    if (settings.notifyActionItems && settings.pushNotifications && actionItems.size() > 0) {
        def itemsList = actionItems.take(3).collect { "- ${it.description}" }.join("\n")
        sendPush("Action Items:\n${itemsList}")
    }
}

// ==================== Cross-Platform Integration ====================

def startGranolaRecording(claudeData) {
    if (!atomicState.granolaAuthToken) {
        log.warn "Cannot start Granola recording - not authenticated"
        return
    }

    def params = [
        uri: granolaApiEndpoint,
        path: "/api/v1/recordings/start",
        headers: ["Authorization": "Bearer ${atomicState.granolaAuthToken}", "Content-Type": "application/json"],
        body: [
            title: claudeData.sessionName ?: "Claude Cowork Session",
            context: claudeData.context ?: "",
            source: "claude_cowork_integration"
        ]
    ]

    try {
        httpPostJson(params) { resp ->
            atomicState.granolaRecordingActive = true
            atomicState.granolaRecordingId = resp.data.recordingId
            log.debug "Granola recording started: ${resp.data.recordingId}"
        }
    } catch (e) {
        log.error "Error starting Granola recording: ${e}"
    }
}

def stopGranolaRecording(data) {
    if (!atomicState.granolaAuthToken || !atomicState.granolaRecordingId) {
        return
    }

    def params = [
        uri: granolaApiEndpoint,
        path: "/api/v1/recordings/${atomicState.granolaRecordingId}/stop",
        headers: ["Authorization": "Bearer ${atomicState.granolaAuthToken}"]
    ]

    try {
        httpPost(params) { resp ->
            log.debug "Granola recording stopped"
            atomicState.granolaRecordingActive = false
            atomicState.granolaRecordingId = null
        }
    } catch (e) {
        log.error "Error stopping Granola recording: ${e}"
    }
}

def triggerClaudeFocusMode(granolaData) {
    if (!atomicState.claudeAuthToken) {
        return
    }

    def params = [
        uri: claudeApiEndpoint,
        path: "/api/v1/focus/activate",
        headers: ["Authorization": "Bearer ${atomicState.claudeAuthToken}", "Content-Type": "application/json"],
        body: [
            trigger: "granola_meeting",
            meetingId: granolaData.meetingId,
            title: granolaData.title
        ]
    ]

    try {
        httpPostJson(params) { resp ->
            log.debug "Claude focus mode triggered from Granola"
        }
    } catch (e) {
        log.error "Error triggering Claude focus mode: ${e}"
    }
}

def shareTranscriptWithClaude(data) {
    def params = [
        uri: claudeApiEndpoint,
        path: "/api/v1/context/add",
        headers: ["Authorization": "Bearer ${atomicState.claudeAuthToken}", "Content-Type": "application/json"],
        body: [
            type: "meeting_transcript",
            source: "granola",
            meetingId: data.meetingId,
            transcriptUrl: data.transcriptUrl
        ]
    ]

    try {
        httpPostJson(params) { resp ->
            log.debug "Transcript shared with Claude"
        }
    } catch (e) {
        log.error "Error sharing transcript with Claude: ${e}"
    }
}

def enhanceSummaryWithClaude(data) {
    def params = [
        uri: claudeApiEndpoint,
        path: "/api/v1/enhance",
        headers: ["Authorization": "Bearer ${atomicState.claudeAuthToken}", "Content-Type": "application/json"],
        body: [
            type: "meeting_summary",
            content: data.summary,
            meetingId: data.meetingId,
            enhancementType: "executive_summary"
        ]
    ]

    try {
        httpPostJson(params) { resp ->
            def enhancedSummary = resp.data.enhanced ?: data.summary
            if (settings.notifySummary && settings.pushNotifications) {
                def truncated = enhancedSummary.length() > 250 ? enhancedSummary.substring(0, 250) + "..." : enhancedSummary
                sendPush("AI-Enhanced Summary: ${truncated}")
            }
        }
    } catch (e) {
        log.error "Error enhancing summary: ${e}"
        // Fallback to original summary
        if (settings.notifySummary && settings.pushNotifications) {
            sendPush("Meeting Summary: ${data.summary}")
        }
    }
}

def shareActionItemsWithClaude(actionItems) {
    def params = [
        uri: claudeApiEndpoint,
        path: "/api/v1/tasks/import",
        headers: ["Authorization": "Bearer ${atomicState.claudeAuthToken}", "Content-Type": "application/json"],
        body: [
            source: "granola",
            items: actionItems.collect { [
                description: it.description,
                assignee: it.assignee,
                dueDate: it.dueDate,
                priority: it.priority ?: "normal"
            ]}
        ]
    ]

    try {
        httpPostJson(params) { resp ->
            log.debug "Action items shared with Claude: ${actionItems.size()} items"
        }
    } catch (e) {
        log.error "Error sharing action items: ${e}"
    }
}

def requestCombinedSummary(session) {
    // Request a combined summary from both platforms
    log.debug "Requesting combined summary for session: ${session.id}"
    // Implementation would aggregate data from both services
}

// ==================== Workspace Automation ====================

def activateWorkspaceMode(mode, data) {
    log.info "Activating workspace mode: ${mode}"

    atomicState.activeMode = mode
    saveDeviceStates()

    def lightLevel = settings.meetingLightLevel ?: 70
    switch (mode) {
        case "focus":
            lightLevel = settings.focusLightLevel ?: 40
            break
        case "collaboration":
            lightLevel = settings.collaborationLightLevel ?: 85
            break
        case "meeting":
            lightLevel = settings.meetingLightLevel ?: 70
            break
    }

    // Adjust lighting
    if (settings.workspaceLights) {
        settings.workspaceLights.each { light ->
            light.setLevel(lightLevel)
            light.on()
        }
    }

    // Turn on privacy indicator
    if (settings.privacyIndicator) {
        settings.privacyIndicator.on()
    }

    // Disable DND devices
    if (settings.dndDevices) {
        settings.dndDevices.each { it.off() }
    }

    // Lock if configured
    if (settings.autoLock && mode == "meeting") {
        settings.autoLock.lock()
    }

    // Adjust thermostat
    if (settings.thermostat && settings.meetingTemp) {
        settings.thermostat.setCoolingSetpoint(settings.meetingTemp)
    }

    // Adjust shades for video calls
    if (settings.windowShades && (mode == "meeting" || mode == "collaboration")) {
        settings.windowShades.each { it.setPosition(50) }
    }

    // Announce if enabled
    if (settings.announceSessionStart && settings.announcementSpeaker) {
        def announcement = getModeAnnouncement(mode, data)
        settings.announcementSpeaker.speak(announcement)
    }
}

def deactivateWorkspaceMode() {
    log.info "Deactivating workspace mode"

    atomicState.activeMode = null

    // Turn off privacy indicator
    if (settings.privacyIndicator) {
        settings.privacyIndicator.off()
    }

    // Restore device states
    restoreDeviceStates()
}

def saveDeviceStates() {
    def states = [:]

    if (settings.workspaceLights) {
        settings.workspaceLights.each { light ->
            states["light_${light.id}"] = [switch: light.currentSwitch, level: light.currentLevel]
        }
    }

    if (settings.dndDevices) {
        settings.dndDevices.each { device ->
            states["dnd_${device.id}"] = [switch: device.currentSwitch]
        }
    }

    atomicState.savedDeviceStates = states
}

def restoreDeviceStates() {
    def states = atomicState.savedDeviceStates ?: [:]

    if (settings.workspaceLights) {
        settings.workspaceLights.each { light ->
            def saved = states["light_${light.id}"]
            if (saved) {
                if (saved.level) light.setLevel(saved.level)
                if (saved.switch == "off") light.off()
            }
        }
    }

    if (settings.dndDevices) {
        settings.dndDevices.each { device ->
            def saved = states["dnd_${device.id}"]
            if (saved?.switch == "on") device.on()
        }
    }
}

def getModeAnnouncement(mode, data) {
    switch (mode) {
        case "focus":
            return "Focus mode activated"
        case "collaboration":
            return "Collaboration mode activated"
        case "meeting":
            return data?.title ? "Meeting started: ${data.title}" : "Meeting mode activated"
        case "session":
            return "Work session started"
        default:
            return "Workspace mode activated"
    }
}

// ==================== Unified Endpoints ====================

def unifiedSessionStart() {
    log.debug "Unified session start"

    def data = request.JSON ?: params

    // Start both Claude session and Granola recording
    if (atomicState.claudeAuthToken) {
        handleClaudeSessionStart(data)
    }
    if (atomicState.granolaAuthToken && settings.autoStartTranscription) {
        startGranolaRecording(data)
    }

    return [status: "ok", sessionId: atomicState.currentSession?.id]
}

def unifiedSessionEnd() {
    log.debug "Unified session end"

    def data = request.JSON ?: params

    if (atomicState.currentSession) {
        handleClaudeSessionEnd(data)
    }
    if (atomicState.granolaRecordingActive) {
        stopGranolaRecording(data)
    }

    return [status: "ok"]
}

def getSyncStatus() {
    return [
        claudeConnected: atomicState.claudeAuthToken ? true : false,
        granolaConnected: atomicState.granolaAuthToken ? true : false,
        activeMode: atomicState.activeMode,
        currentSession: atomicState.currentSession,
        granolaRecording: atomicState.granolaRecordingActive ?: false
    ]
}

// ==================== Utility Methods ====================

def notifySessionEvent(message, data) {
    if (settings.pushNotifications) {
        sendPush(message)
    }
}

def installed() {
    log.debug "Installed with settings: ${settings}"
    initialize()
}

def updated() {
    log.debug "Updated with settings: ${settings}"
    unsubscribe()
    unschedule()
    initialize()
}

def initialize() {
    log.debug "Initializing Claude + Granola bridge"

    atomicState.currentSession = null
    atomicState.activeMode = null
    atomicState.granolaRecordingActive = false

    // Register webhooks if authenticated
    if (atomicState.claudeAuthToken) {
        registerClaudeWebhook()
    }
    if (atomicState.granolaAuthToken) {
        registerGranolaWebhook()
    }

    // Schedule token refresh
    runEvery1Hour("refreshTokens")

    if (settings.pushNotifications) {
        sendPush("Claude + Granola bridge is ready")
    }
}

def refreshTokens() {
    refreshClaudeToken()
    refreshGranolaToken()
}

def refreshClaudeToken() {
    if (!atomicState.claudeRefreshToken) return

    try {
        httpPost(uri: "${claudeApiEndpoint}/oauth/token", body: [
            grant_type: "refresh_token",
            refresh_token: atomicState.claudeRefreshToken,
            client_id: claudeClientId,
            client_secret: claudeClientSecret
        ]) { resp ->
            atomicState.claudeAuthToken = resp.data.access_token
            if (resp.data.refresh_token) atomicState.claudeRefreshToken = resp.data.refresh_token
        }
    } catch (e) {
        log.error "Error refreshing Claude token: ${e}"
    }
}

def refreshGranolaToken() {
    if (!atomicState.granolaRefreshToken) return

    try {
        httpPost(uri: "${granolaApiEndpoint}/oauth/token", body: [
            grant_type: "refresh_token",
            refresh_token: atomicState.granolaRefreshToken,
            client_id: granolaClientId,
            client_secret: granolaClientSecret
        ]) { resp ->
            atomicState.granolaAuthToken = resp.data.access_token
            if (resp.data.refresh_token) atomicState.granolaRefreshToken = resp.data.refresh_token
        }
    } catch (e) {
        log.error "Error refreshing Granola token: ${e}"
    }
}

def renderConnectionSuccess(serviceName) {
    def html = """
        <!DOCTYPE html>
        <html>
            <head>
                <meta name="viewport" content="width=640">
                <title>${serviceName} Connected</title>
                <style>
                    body { font-family: -apple-system, sans-serif; text-align: center; padding: 40px; }
                    .success { color: #4CAF50; font-size: 24px; }
                </style>
            </head>
            <body>
                <div class="success">
                    <p>${serviceName} is now connected!</p>
                    <p>Click 'Done' to continue setup.</p>
                </div>
            </body>
        </html>
    """
    render contentType: 'text/html', data: html
}

def renderConnectionFailure(serviceName) {
    def html = """
        <!DOCTYPE html>
        <html>
            <head>
                <meta name="viewport" content="width=640">
                <title>Connection Failed</title>
                <style>
                    body { font-family: -apple-system, sans-serif; text-align: center; padding: 40px; }
                    .error { color: #F44336; font-size: 24px; }
                </style>
            </head>
            <body>
                <div class="error">
                    <p>Could not connect to ${serviceName}</p>
                    <p>Please try again.</p>
                </div>
            </body>
        </html>
    """
    render contentType: 'text/html', data: html
}

def toJson(Map m) { return groovy.json.JsonOutput.toJson(m) }
def toQueryString(Map m) { return m.collect { k, v -> "${k}=${URLEncoder.encode(v.toString())}" }.sort().join("&") }

// URL builders
def getServerUrl() { return "https://graph.api.smartthings.com" }
def getShardUrl() { return getApiServerUrl() }
def buildClaudeRedirectUrl() { return "${serverUrl}/oauth/initialize?appId=${app.id}&access_token=${atomicState.accessToken}&apiServerUrl=${shardUrl}&service=claude" }
def buildGranolaRedirectUrl() { return "${serverUrl}/oauth/initialize?appId=${app.id}&access_token=${atomicState.accessToken}&apiServerUrl=${shardUrl}&service=granola" }
def getClaudeCallbackUrl() { return "https://graph.api.smartthings.com/oauth/callback" }
def getGranolaCallbackUrl() { return "https://graph.api.smartthings.com/oauth/callback" }

// API endpoints
def getClaudeApiEndpoint() { return "https://api.claude.ai/cowork" }
def getGranolaApiEndpoint() { return "https://api.granola.ai" }

// Client credentials
def getClaudeClientId() { return appSettings.claudeClientId }
def getClaudeClientSecret() { return appSettings.claudeClientSecret }
def getGranolaClientId() { return appSettings.granolaClientId }
def getGranolaClientSecret() { return appSettings.granolaClientSecret }
