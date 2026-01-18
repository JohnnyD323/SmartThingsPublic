/**
 *  Granola AI (Connect)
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
 *  Granola AI Service Manager
 *
 *  Author: SmartThings
 *  Date: 2024-01-15
 *
 *  Integrates Granola AI meeting notes and transcription service with SmartThings for
 *  intelligent meeting automation, environment optimization, and smart notifications.
 */

include 'localization'

definition(
    name: "Granola AI (Connect)",
    namespace: "smartthings",
    author: "SmartThings",
    description: "Connect your Granola AI account to SmartThings for meeting-aware home automation.",
    category: "SmartThings Labs",
    iconUrl: "https://s3.amazonaws.com/smartapp-icons/Partner/granola-ai.png",
    iconX2Url: "https://s3.amazonaws.com/smartapp-icons/Partner/granola-ai@2x.png",
    oauth: [displayName: "Granola AI", displayLink: "https://granola.ai"],
    singleInstance: true
) {
    appSetting "clientId"
    appSetting "clientSecret"
}

preferences {
    page(name: "auth", title: "Granola AI", content: "authPage", nextPage: "meetingDevicesPage", install: false)
    page(name: "meetingDevicesPage", title: "Meeting Devices", content: "meetingDevicesPage", nextPage: "notificationsPage", install: false)
    page(name: "notificationsPage", title: "Notifications", content: "notificationsPage", install: true)
}

mappings {
    path("/oauth/initialize") { action: [GET: "oauthInitUrl"] }
    path("/oauth/callback") { action: [GET: "callback"] }
    path("/webhook") { action: [POST: "webhookHandler", GET: "webhookHandler"] }
    path("/meeting/start") { action: [POST: "meetingStartHandler"] }
    path("/meeting/end") { action: [POST: "meetingEndHandler"] }
    path("/meeting/reminder") { action: [POST: "meetingReminderHandler"] }
}

def authPage() {
    log.debug "authPage()"

    if (!atomicState.accessToken) {
        atomicState.accessToken = createAccessToken()
    }

    def description
    def uninstallAllowed = false
    def oauthTokenProvided = false

    if (atomicState.authToken) {
        description = "You are connected to Granola AI."
        uninstallAllowed = true
        oauthTokenProvided = true
    } else {
        description = "Click to enter Granola AI credentials"
    }

    def redirectUrl = buildRedirectUrl
    log.debug "RedirectUrl = ${redirectUrl}"

    if (!oauthTokenProvided) {
        return dynamicPage(name: "auth", title: "Login", nextPage: "", uninstall: uninstallAllowed) {
            section() {
                paragraph "Tap below to log in to your Granola AI account and authorize SmartThings access for meeting-aware automation."
                href url: redirectUrl, style: "embedded", required: true, title: "Granola AI", description: description
            }
        }
    } else {
        return meetingDevicesPage()
    }
}

def meetingDevicesPage() {
    dynamicPage(name: "meetingDevicesPage", title: "Configure Meeting Automation", nextPage: "notificationsPage", install: false) {
        section("Meeting Mode Lighting") {
            paragraph "Configure how your lights behave during meetings."
            input "meetingLights", "capability.switchLevel", title: "Lights to adjust during meetings", multiple: true, required: false
            input "meetingLightLevel", "number", title: "Meeting light level (0-100)", range: "0..100", defaultValue: 70, required: false
            input "meetingLightColor", "enum", title: "Meeting light color temperature", options: ["Warm", "Neutral", "Cool", "Video Call Optimized"], defaultValue: "Video Call Optimized", required: false
        }

        section("Do Not Disturb") {
            paragraph "Automatically enable do-not-disturb settings during meetings."
            input "dndSwitches", "capability.switch", title: "Devices to turn off during meetings", multiple: true, required: false
            input "dndLocks", "capability.lock", title: "Locks to engage during meetings", multiple: true, required: false
            input "silentMode", "bool", title: "Mute notification devices during meetings", defaultValue: true
        }

        section("Meeting Environment") {
            input "meetingThermostat", "capability.thermostat", title: "Thermostat to adjust", required: false
            input "meetingTemp", "number", title: "Meeting temperature (F)", range: "60..80", defaultValue: 70, required: false
            input "meetingFan", "capability.switch", title: "Fan to control", required: false
        }

        section("Camera & Privacy") {
            input "privacyIndicator", "capability.switch", title: "Privacy/On-Air indicator light", required: false
            input "privacyShades", "capability.windowShade", title: "Window shades to adjust", multiple: true, required: false
            input "shadesPosition", "number", title: "Shade position during video calls (0-100)", range: "0..100", defaultValue: 50, required: false
        }
    }
}

def notificationsPage() {
    dynamicPage(name: "notificationsPage", title: "Configure Notifications", install: true, uninstall: true) {
        section("Meeting Reminders") {
            input "reminderMinutes", "number", title: "Remind me X minutes before meetings", range: "1..60", defaultValue: 5, required: false
            input "reminderSpeaker", "capability.speechSynthesis", title: "Announce reminders on speaker", required: false
            input "reminderPush", "bool", title: "Send push notification reminders", defaultValue: true
        }

        section("Meeting Summary Notifications") {
            input "summaryPush", "bool", title: "Send meeting summary after meetings", defaultValue: true
            input "summaryActionItems", "bool", title: "Highlight action items in summary", defaultValue: true
        }

        section("Calendar Integration") {
            input "autoSyncCalendar", "bool", title: "Auto-sync with calendar for meeting detection", defaultValue: true
            input "calendarLookahead", "number", title: "Calendar lookahead (hours)", range: "1..24", defaultValue: 8, required: false
        }

        section("Advanced Settings") {
            input "meetingMinDuration", "number", title: "Minimum meeting duration to trigger automation (minutes)", range: "1..60", defaultValue: 5, required: false
            input "restoreAfterMeeting", "bool", title: "Restore device states after meeting ends", defaultValue: true
            input "debugMode", "bool", title: "Enable debug logging", defaultValue: false
        }
    }
}

def oauthInitUrl() {
    log.debug "oauthInitUrl with callback: ${callbackUrl}"

    atomicState.oauthInitState = UUID.randomUUID().toString()

    def oauthParams = [
        response_type: "code",
        scope: "meetings:read meetings:write transcripts:read calendar:read webhooks:write",
        client_id: smartThingsClientId,
        state: atomicState.oauthInitState,
        redirect_uri: callbackUrl
    ]

    redirect(location: "${apiEndpoint}/oauth/authorize?${toQueryString(oauthParams)}")
}

def callback() {
    log.debug "callback()>> params: $params, params.code ${params.code}"

    def code = params.code
    def oauthState = params.state

    if (oauthState == atomicState.oauthInitState) {
        def tokenParams = [
            grant_type: "authorization_code",
            code: code,
            client_id: smartThingsClientId,
            client_secret: smartThingsClientSecret,
            redirect_uri: callbackUrl
        ]

        def tokenUrl = "${apiEndpoint}/oauth/token"

        try {
            httpPost(uri: tokenUrl, body: tokenParams) { resp ->
                atomicState.refreshToken = resp.data.refresh_token
                atomicState.authToken = resp.data.access_token
                atomicState.tokenExpiry = now() + (resp.data.expires_in * 1000)
            }

            if (atomicState.authToken) {
                success()
            } else {
                fail()
            }
        } catch (e) {
            log.error "Error getting access token: ${e}"
            fail()
        }
    } else {
        log.error "callback() failed oauthState != atomicState.oauthInitState"
        fail()
    }
}

def success() {
    def message = """
        <p>Your Granola AI account is now connected to SmartThings!</p>
        <p>Click 'Done' to finish setup.</p>
    """
    connectionStatus(message)
}

def fail() {
    def message = """
        <p>The connection could not be established!</p>
        <p>Click 'Done' to return to the menu.</p>
    """
    connectionStatus(message)
}

def connectionStatus(message, redirectUrl = null) {
    def redirectHtml = ""
    if (redirectUrl) {
        redirectHtml = """
            <meta http-equiv="refresh" content="3; url=${redirectUrl}" />
        """
    }

    def html = """
        <!DOCTYPE html>
        <html>
            <head>
                <meta name="viewport" content="width=640">
                <title>Granola AI & SmartThings connection</title>
                <style type="text/css">
                    @font-face {
                        font-family: 'Swiss 721 W01 Thin';
                        src: url('https://s3.amazonaws.com/smartapp-icons/Partner/fonts/swiss-721-thin-webfont.eot');
                        src: url('https://s3.amazonaws.com/smartapp-icons/Partner/fonts/swiss-721-thin-webfont.eot?#iefix') format('embedded-opentype'),
                        url('https://s3.amazonaws.com/smartapp-icons/Partner/fonts/swiss-721-thin-webfont.woff') format('woff'),
                        url('https://s3.amazonaws.com/smartapp-icons/Partner/fonts/swiss-721-thin-webfont.ttf') format('truetype'),
                        url('https://s3.amazonaws.com/smartapp-icons/Partner/fonts/swiss-721-thin-webfont.svg#swis721_th_btthin') format('svg');
                        font-weight: normal;
                        font-style: normal;
                    }
                    .container {
                        width: 90%;
                        padding: 4%;
                        text-align: center;
                    }
                    img {
                        vertical-align: middle;
                    }
                    p {
                        font-size: 2.2em;
                        font-family: 'Swiss 721 W01 Thin';
                        text-align: center;
                        color: #666666;
                        padding: 0 40px;
                        margin-bottom: 0;
                    }
                </style>
            </head>
            <body>
                <div class="container">
                    <img src="https://s3.amazonaws.com/smartapp-icons/Partner/granola-ai%402x.png" alt="Granola AI icon" />
                    <img src="https://s3.amazonaws.com/smartapp-icons/Partner/support/connected-device-icn%402x.png" alt="connected device icon" />
                    <img src="https://s3.amazonaws.com/smartapp-icons/Partner/support/st-logo%402x.png" alt="SmartThings logo" />
                    ${message}
                </div>
            </body>
        </html>
    """

    render contentType: 'text/html', data: html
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
    log.debug "Initializing Granola AI connection"

    atomicState.currentMeeting = null
    atomicState.meetingModeActive = false
    atomicState.previousDeviceStates = [:]

    // Register webhook with Granola AI
    registerWebhook()

    // Schedule token refresh
    runEvery1Hour("refreshAuthToken")

    // Schedule calendar sync if enabled
    if (settings.autoSyncCalendar) {
        runEvery30Minutes("syncUpcomingMeetings")
        syncUpcomingMeetings()
    }

    // Send connection notification
    if (settings.reminderPush) {
        sendPush("Granola AI is now connected to SmartThings")
    }
}

def registerWebhook() {
    if (!atomicState.authToken) {
        log.warn "Cannot register webhook - not authenticated"
        return
    }

    def webhookUrl = "${getApiServerUrl()}/api/smartapps/installations/${app.id}/webhook?access_token=${atomicState.accessToken}"

    def params = [
        uri: apiEndpoint,
        path: "/api/v1/webhooks",
        headers: [
            "Authorization": "Bearer ${atomicState.authToken}",
            "Content-Type": "application/json"
        ],
        body: [
            url: webhookUrl,
            events: [
                "meeting.starting",
                "meeting.started",
                "meeting.ended",
                "meeting.reminder",
                "transcript.ready",
                "summary.ready",
                "action_items.extracted"
            ]
        ]
    ]

    try {
        httpPostJson(params) { resp ->
            if (resp.status == 200 || resp.status == 201) {
                atomicState.webhookId = resp.data.id
                log.debug "Webhook registered successfully: ${resp.data.id}"
            }
        }
    } catch (e) {
        log.error "Error registering webhook: ${e}"
    }
}

def webhookHandler() {
    log.debug "Webhook received: ${params}"

    def eventType = params.event ?: request.JSON?.event
    def eventData = request.JSON?.data ?: params

    if (settings.debugMode) {
        log.debug "Event type: ${eventType}, Data: ${eventData}"
    }

    switch (eventType) {
        case "meeting.starting":
            handleMeetingReminder(eventData)
            break
        case "meeting.started":
            handleMeetingStart(eventData)
            break
        case "meeting.ended":
            handleMeetingEnd(eventData)
            break
        case "meeting.reminder":
            handleMeetingReminder(eventData)
            break
        case "transcript.ready":
            handleTranscriptReady(eventData)
            break
        case "summary.ready":
            handleSummaryReady(eventData)
            break
        case "action_items.extracted":
            handleActionItems(eventData)
            break
        default:
            log.debug "Unknown event type: ${eventType}"
    }

    return [status: "ok"]
}

def meetingStartHandler() {
    log.debug "Meeting start handler called"
    handleMeetingStart(request.JSON ?: params)
    return [status: "ok"]
}

def meetingEndHandler() {
    log.debug "Meeting end handler called"
    handleMeetingEnd(request.JSON ?: params)
    return [status: "ok"]
}

def meetingReminderHandler() {
    log.debug "Meeting reminder handler called"
    handleMeetingReminder(request.JSON ?: params)
    return [status: "ok"]
}

def handleMeetingStart(data) {
    log.info "Granola AI meeting started: ${data}"

    atomicState.currentMeeting = [
        id: data.meetingId ?: UUID.randomUUID().toString(),
        title: data.title ?: "Meeting",
        startTime: now(),
        participants: data.participants ?: [],
        isVideoCall: data.isVideoCall ?: false
    ]

    // Save current device states before activating meeting mode
    saveCurrentDeviceStates()

    // Activate meeting mode
    activateMeetingMode(data)
}

def handleMeetingEnd(data) {
    log.info "Granola AI meeting ended: ${data}"

    def meeting = atomicState.currentMeeting
    if (meeting) {
        def duration = (now() - meeting.startTime) / 60000 // minutes

        if (duration >= (settings.meetingMinDuration ?: 5)) {
            log.debug "Meeting duration: ${duration} minutes"
        }
    }

    // Deactivate meeting mode
    deactivateMeetingMode(data)

    atomicState.currentMeeting = null
}

def handleMeetingReminder(data) {
    log.info "Meeting reminder: ${data}"

    def meetingTitle = data.title ?: "Upcoming meeting"
    def minutesUntil = data.minutesUntil ?: settings.reminderMinutes ?: 5

    if (settings.reminderPush) {
        sendPush("Meeting reminder: ${meetingTitle} starts in ${minutesUntil} minutes")
    }

    if (settings.reminderSpeaker) {
        settings.reminderSpeaker.speak("Reminder: ${meetingTitle} starts in ${minutesUntil} minutes")
    }
}

def handleTranscriptReady(data) {
    log.info "Transcript ready for meeting: ${data.meetingId}"

    if (settings.summaryPush) {
        sendPush("Granola AI: Transcript ready for your meeting")
    }
}

def handleSummaryReady(data) {
    log.info "Summary ready for meeting: ${data}"

    if (settings.summaryPush) {
        def summary = data.summary ?: "Meeting summary is ready"
        def truncatedSummary = summary.length() > 200 ? summary.substring(0, 200) + "..." : summary
        sendPush("Granola AI Summary: ${truncatedSummary}")
    }
}

def handleActionItems(data) {
    log.info "Action items extracted: ${data}"

    if (settings.summaryActionItems && settings.summaryPush) {
        def actionItems = data.actionItems ?: []
        if (actionItems.size() > 0) {
            def itemsList = actionItems.take(5).collect { "- ${it.description}" }.join("\n")
            sendPush("Granola AI Action Items:\n${itemsList}")
        }
    }
}

def saveCurrentDeviceStates() {
    def states = [:]

    // Save light states
    if (settings.meetingLights) {
        settings.meetingLights.each { light ->
            states["light_${light.id}"] = [
                switch: light.currentSwitch,
                level: light.currentLevel
            ]
        }
    }

    // Save DND switch states
    if (settings.dndSwitches) {
        settings.dndSwitches.each { sw ->
            states["switch_${sw.id}"] = [
                switch: sw.currentSwitch
            ]
        }
    }

    // Save thermostat state
    if (settings.meetingThermostat) {
        states["thermostat"] = [
            coolingSetpoint: settings.meetingThermostat.currentCoolingSetpoint,
            heatingSetpoint: settings.meetingThermostat.currentHeatingSetpoint
        ]
    }

    // Save shade positions
    if (settings.privacyShades) {
        settings.privacyShades.each { shade ->
            states["shade_${shade.id}"] = [
                position: shade.currentPosition
            ]
        }
    }

    atomicState.previousDeviceStates = states
}

def activateMeetingMode(data) {
    log.info "Activating meeting mode"

    atomicState.meetingModeActive = true

    // Adjust meeting lights
    if (settings.meetingLights) {
        settings.meetingLights.each { light ->
            light.setLevel(settings.meetingLightLevel ?: 70)
            light.on()
        }
    }

    // Turn off DND devices
    if (settings.dndSwitches) {
        settings.dndSwitches.each { sw ->
            sw.off()
        }
    }

    // Lock DND locks
    if (settings.dndLocks) {
        settings.dndLocks.each { lock ->
            lock.lock()
        }
    }

    // Adjust thermostat
    if (settings.meetingThermostat && settings.meetingTemp) {
        settings.meetingThermostat.setCoolingSetpoint(settings.meetingTemp)
        settings.meetingThermostat.setHeatingSetpoint(settings.meetingTemp - 2)
    }

    // Turn on privacy indicator
    if (settings.privacyIndicator) {
        settings.privacyIndicator.on()
    }

    // Adjust window shades for video calls
    def meeting = atomicState.currentMeeting
    if (meeting?.isVideoCall && settings.privacyShades) {
        settings.privacyShades.each { shade ->
            shade.setPosition(settings.shadesPosition ?: 50)
        }
    }

    // Control fan
    if (settings.meetingFan) {
        settings.meetingFan.on()
    }

    if (settings.reminderPush) {
        def meetingTitle = meeting?.title ?: "Meeting"
        sendPush("Meeting mode activated for: ${meetingTitle}")
    }

    if (settings.reminderSpeaker) {
        settings.reminderSpeaker.speak("Meeting mode activated")
    }
}

def deactivateMeetingMode(data) {
    log.info "Deactivating meeting mode"

    atomicState.meetingModeActive = false

    // Turn off privacy indicator
    if (settings.privacyIndicator) {
        settings.privacyIndicator.off()
    }

    // Restore previous device states if enabled
    if (settings.restoreAfterMeeting) {
        restoreDeviceStates()
    }

    if (settings.reminderPush) {
        sendPush("Meeting mode deactivated")
    }
}

def restoreDeviceStates() {
    def states = atomicState.previousDeviceStates ?: [:]

    // Restore light states
    if (settings.meetingLights) {
        settings.meetingLights.each { light ->
            def prevState = states["light_${light.id}"]
            if (prevState) {
                if (prevState.level) {
                    light.setLevel(prevState.level)
                }
                if (prevState.switch == "off") {
                    light.off()
                }
            }
        }
    }

    // Restore DND switch states
    if (settings.dndSwitches) {
        settings.dndSwitches.each { sw ->
            def prevState = states["switch_${sw.id}"]
            if (prevState?.switch == "on") {
                sw.on()
            }
        }
    }

    // Restore thermostat
    if (settings.meetingThermostat) {
        def prevState = states["thermostat"]
        if (prevState) {
            if (prevState.coolingSetpoint) {
                settings.meetingThermostat.setCoolingSetpoint(prevState.coolingSetpoint)
            }
            if (prevState.heatingSetpoint) {
                settings.meetingThermostat.setHeatingSetpoint(prevState.heatingSetpoint)
            }
        }
    }

    // Restore shade positions
    if (settings.privacyShades) {
        settings.privacyShades.each { shade ->
            def prevState = states["shade_${shade.id}"]
            if (prevState?.position != null) {
                shade.setPosition(prevState.position)
            }
        }
    }

    log.debug "Device states restored"
}

def syncUpcomingMeetings() {
    if (!atomicState.authToken) {
        log.warn "Cannot sync meetings - not authenticated"
        return
    }

    def lookahead = (settings.calendarLookahead ?: 8) * 60 * 60 * 1000 // Convert hours to milliseconds
    def endTime = now() + lookahead

    def params = [
        uri: apiEndpoint,
        path: "/api/v1/meetings/upcoming",
        headers: [
            "Authorization": "Bearer ${atomicState.authToken}"
        ],
        query: [
            from: now(),
            to: endTime
        ]
    ]

    try {
        httpGet(params) { resp ->
            if (resp.status == 200) {
                def meetings = resp.data.meetings ?: []
                atomicState.upcomingMeetings = meetings

                // Schedule reminders for upcoming meetings
                meetings.each { meeting ->
                    scheduleMeetingReminder(meeting)
                }

                log.debug "Synced ${meetings.size()} upcoming meetings"
            }
        }
    } catch (e) {
        log.error "Error syncing meetings: ${e}"
    }
}

def scheduleMeetingReminder(meeting) {
    def reminderTime = meeting.startTime - ((settings.reminderMinutes ?: 5) * 60 * 1000)

    if (reminderTime > now()) {
        def reminderDate = new Date(reminderTime)
        runOnce(reminderDate, "sendScheduledReminder", [data: [meeting: meeting]])
        log.debug "Scheduled reminder for meeting: ${meeting.title} at ${reminderDate}"
    }
}

def sendScheduledReminder(data) {
    def meeting = data.meeting
    handleMeetingReminder([
        title: meeting.title,
        minutesUntil: settings.reminderMinutes ?: 5
    ])
}

private refreshAuthToken() {
    log.debug "Refreshing auth token"

    if (!atomicState.refreshToken) {
        log.warn "Cannot refresh OAuth token - no refresh token stored"
        return
    }

    def refreshParams = [
        uri: apiEndpoint,
        path: "/oauth/token",
        body: [
            grant_type: "refresh_token",
            refresh_token: atomicState.refreshToken,
            client_id: smartThingsClientId,
            client_secret: smartThingsClientSecret
        ]
    ]

    try {
        httpPost(refreshParams) { resp ->
            if (resp.status == 200) {
                log.debug "Token refreshed successfully"
                atomicState.authToken = resp.data.access_token
                if (resp.data.refresh_token) {
                    atomicState.refreshToken = resp.data.refresh_token
                }
                atomicState.tokenExpiry = now() + (resp.data.expires_in * 1000)
            }
        }
    } catch (e) {
        log.error "Error refreshing token: ${e}"
    }
}

def toJson(Map m) {
    return groovy.json.JsonOutput.toJson(m)
}

def toQueryString(Map m) {
    return m.collect { k, v -> "${k}=${URLEncoder.encode(v.toString())}" }.sort().join("&")
}

def getServerUrl() { return "https://graph.api.smartthings.com" }
def getShardUrl() { return getApiServerUrl() }
def getCallbackUrl() { return "https://graph.api.smartthings.com/oauth/callback" }
def getBuildRedirectUrl() { return "${serverUrl}/oauth/initialize?appId=${app.id}&access_token=${atomicState.accessToken}&apiServerUrl=${shardUrl}" }
def getApiEndpoint() { return "https://api.granola.ai" }
def getSmartThingsClientId() { return appSettings.clientId }
def getSmartThingsClientSecret() { return appSettings.clientSecret }

def debugEvent(message, displayEvent = false) {
    def results = [
        name: "appdebug",
        descriptionText: message,
        displayed: displayEvent
    ]
    log.debug "Generating AppDebug Event: ${results}"
    sendEvent(results)
}
