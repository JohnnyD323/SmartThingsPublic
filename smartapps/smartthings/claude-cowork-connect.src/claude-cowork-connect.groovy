/**
 *  Claude Cowork (Connect)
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
 *  Claude Cowork Service Manager
 *
 *  Author: SmartThings
 *  Date: 2024-01-15
 *
 *  Integrates Claude Cowork AI collaboration features with SmartThings for intelligent
 *  home automation during work sessions, focus modes, and collaborative meetings.
 */

include 'localization'

definition(
    name: "Claude Cowork (Connect)",
    namespace: "smartthings",
    author: "SmartThings",
    description: "Connect your Claude Cowork account to SmartThings for AI-powered workspace automation.",
    category: "SmartThings Labs",
    iconUrl: "https://s3.amazonaws.com/smartapp-icons/Partner/claude-cowork.png",
    iconX2Url: "https://s3.amazonaws.com/smartapp-icons/Partner/claude-cowork@2x.png",
    oauth: [displayName: "Claude Cowork", displayLink: "https://claude.ai"],
    singleInstance: true
) {
    appSetting "clientId"
    appSetting "clientSecret"
}

preferences {
    page(name: "auth", title: "Claude Cowork", content: "authPage", nextPage: "devicePage", install: false)
    page(name: "devicePage", title: "Configure Devices", content: "devicePage", install: true)
}

mappings {
    path("/oauth/initialize") { action: [GET: "oauthInitUrl"] }
    path("/oauth/callback") { action: [GET: "callback"] }
    path("/webhook") { action: [POST: "webhookHandler", GET: "webhookHandler"] }
    path("/session/start") { action: [POST: "sessionStartHandler"] }
    path("/session/end") { action: [POST: "sessionEndHandler"] }
    path("/focus/toggle") { action: [POST: "focusModeToggle"] }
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
        description = "You are connected to Claude Cowork."
        uninstallAllowed = true
        oauthTokenProvided = true
    } else {
        description = "Click to enter Claude Cowork credentials"
    }

    def redirectUrl = buildRedirectUrl
    log.debug "RedirectUrl = ${redirectUrl}"

    if (!oauthTokenProvided) {
        return dynamicPage(name: "auth", title: "Login", nextPage: "", uninstall: uninstallAllowed) {
            section() {
                paragraph "Tap below to log in to your Claude Cowork account and authorize SmartThings access."
                href url: redirectUrl, style: "embedded", required: true, title: "Claude Cowork", description: description
            }
        }
    } else {
        return devicePage()
    }
}

def devicePage() {
    def uninstallAllowed = atomicState.authToken ? true : false

    dynamicPage(name: "devicePage", title: "Configure Workspace Automation", uninstall: uninstallAllowed, install: true) {
        section("Focus Mode Devices") {
            paragraph "Select devices to control when entering focus mode during Claude Cowork sessions."
            input "focusLights", "capability.switch", title: "Lights to dim/adjust", multiple: true, required: false
            input "focusLightLevel", "number", title: "Focus mode light level (0-100)", range: "0..100", defaultValue: 40, required: false
            input "focusSwitchesOff", "capability.switch", title: "Switches to turn off", multiple: true, required: false
        }

        section("Collaboration Mode Devices") {
            paragraph "Select devices to control when entering collaboration mode."
            input "collabLights", "capability.switch", title: "Lights to brighten", multiple: true, required: false
            input "collabLightLevel", "number", title: "Collaboration light level (0-100)", range: "0..100", defaultValue: 80, required: false
        }

        section("Session Notifications") {
            input "notifyOnSession", "bool", title: "Send push notifications for session events", defaultValue: true
            input "sessionSpeaker", "capability.speechSynthesis", title: "Announce session events on speaker", required: false
        }

        section("Work Hours Automation") {
            input "workStartTime", "time", title: "Work day start time", required: false
            input "workEndTime", "time", title: "Work day end time", required: false
            input "workDaysOnly", "bool", title: "Only automate on weekdays", defaultValue: true
        }
    }
}

def oauthInitUrl() {
    log.debug "oauthInitUrl with callback: ${callbackUrl}"

    atomicState.oauthInitState = UUID.randomUUID().toString()

    def oauthParams = [
        response_type: "code",
        scope: "cowork:read cowork:write sessions:read sessions:write",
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
        <p>Your Claude Cowork account is now connected to SmartThings!</p>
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
                <title>Claude Cowork & SmartThings connection</title>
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
                    <img src="https://s3.amazonaws.com/smartapp-icons/Partner/claude-cowork%402x.png" alt="Claude Cowork icon" />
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
    initialize()
}

def initialize() {
    log.debug "Initializing Claude Cowork connection"

    atomicState.currentSession = null
    atomicState.focusModeActive = false

    // Register webhook with Claude Cowork API
    registerWebhook()

    // Schedule token refresh
    runEvery1Hour("refreshAuthToken")

    // Send connection notification
    if (settings.notifyOnSession) {
        sendPush("Claude Cowork is now connected to SmartThings")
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
            events: ["session.start", "session.end", "focus.start", "focus.end", "collaboration.start", "collaboration.end"]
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

    switch (eventType) {
        case "session.start":
            handleSessionStart(eventData)
            break
        case "session.end":
            handleSessionEnd(eventData)
            break
        case "focus.start":
            activateFocusMode(eventData)
            break
        case "focus.end":
            deactivateFocusMode(eventData)
            break
        case "collaboration.start":
            activateCollaborationMode(eventData)
            break
        case "collaboration.end":
            deactivateCollaborationMode(eventData)
            break
        default:
            log.debug "Unknown event type: ${eventType}"
    }

    return [status: "ok"]
}

def sessionStartHandler() {
    log.debug "Session start handler called"
    handleSessionStart(request.JSON ?: params)
    return [status: "ok"]
}

def sessionEndHandler() {
    log.debug "Session end handler called"
    handleSessionEnd(request.JSON ?: params)
    return [status: "ok"]
}

def focusModeToggle() {
    log.debug "Focus mode toggle called"
    if (atomicState.focusModeActive) {
        deactivateFocusMode([:])
    } else {
        activateFocusMode([:])
    }
    return [status: "ok", focusModeActive: atomicState.focusModeActive]
}

def handleSessionStart(data) {
    log.info "Claude Cowork session started: ${data}"

    if (!isWithinWorkHours()) {
        log.debug "Outside work hours, skipping automation"
        return
    }

    atomicState.currentSession = [
        id: data.sessionId ?: UUID.randomUUID().toString(),
        startTime: now(),
        type: data.sessionType ?: "general"
    ]

    if (settings.notifyOnSession) {
        def sessionType = data.sessionType ?: "work"
        sendPush("Claude Cowork ${sessionType} session started")
    }

    if (settings.sessionSpeaker) {
        settings.sessionSpeaker.speak("Claude Cowork session started")
    }
}

def handleSessionEnd(data) {
    log.info "Claude Cowork session ended: ${data}"

    def session = atomicState.currentSession
    if (session) {
        def duration = (now() - session.startTime) / 60000 // minutes
        log.debug "Session duration: ${duration} minutes"

        if (settings.notifyOnSession) {
            sendPush("Claude Cowork session ended. Duration: ${Math.round(duration)} minutes")
        }

        if (settings.sessionSpeaker) {
            settings.sessionSpeaker.speak("Claude Cowork session ended after ${Math.round(duration)} minutes")
        }
    }

    atomicState.currentSession = null

    // Deactivate any active modes
    if (atomicState.focusModeActive) {
        deactivateFocusMode([:])
    }
}

def activateFocusMode(data) {
    log.info "Activating focus mode"

    atomicState.focusModeActive = true
    atomicState.previousLightStates = [:]

    // Dim focus lights
    if (settings.focusLights) {
        settings.focusLights.each { light ->
            // Save current state
            atomicState.previousLightStates[light.id] = [
                switch: light.currentSwitch,
                level: light.currentLevel
            ]

            // Set to focus level
            if (light.hasCapability("Switch Level")) {
                light.setLevel(settings.focusLightLevel ?: 40)
            }
            light.on()
        }
    }

    // Turn off distraction switches
    if (settings.focusSwitchesOff) {
        settings.focusSwitchesOff.each { sw ->
            sw.off()
        }
    }

    if (settings.notifyOnSession) {
        sendPush("Focus mode activated - workspace optimized for concentration")
    }

    if (settings.sessionSpeaker) {
        settings.sessionSpeaker.speak("Focus mode activated")
    }
}

def deactivateFocusMode(data) {
    log.info "Deactivating focus mode"

    atomicState.focusModeActive = false

    // Restore previous light states
    def previousStates = atomicState.previousLightStates ?: [:]

    if (settings.focusLights) {
        settings.focusLights.each { light ->
            def prevState = previousStates[light.id]
            if (prevState) {
                if (prevState.level && light.hasCapability("Switch Level")) {
                    light.setLevel(prevState.level)
                }
                if (prevState.switch == "off") {
                    light.off()
                }
            }
        }
    }

    if (settings.notifyOnSession) {
        sendPush("Focus mode deactivated")
    }
}

def activateCollaborationMode(data) {
    log.info "Activating collaboration mode"

    atomicState.collaborationModeActive = true

    // Brighten collaboration lights
    if (settings.collabLights) {
        settings.collabLights.each { light ->
            if (light.hasCapability("Switch Level")) {
                light.setLevel(settings.collabLightLevel ?: 80)
            }
            light.on()
        }
    }

    if (settings.notifyOnSession) {
        sendPush("Collaboration mode activated - workspace optimized for teamwork")
    }

    if (settings.sessionSpeaker) {
        settings.sessionSpeaker.speak("Collaboration mode activated")
    }
}

def deactivateCollaborationMode(data) {
    log.info "Deactivating collaboration mode"

    atomicState.collaborationModeActive = false

    if (settings.notifyOnSession) {
        sendPush("Collaboration mode deactivated")
    }
}

def isWithinWorkHours() {
    if (!settings.workStartTime || !settings.workEndTime) {
        return true // No work hours configured, always active
    }

    if (settings.workDaysOnly) {
        def dayOfWeek = new Date().format("E")
        if (dayOfWeek == "Sat" || dayOfWeek == "Sun") {
            return false
        }
    }

    def now = new Date()
    def start = timeToday(settings.workStartTime, location.timeZone)
    def end = timeToday(settings.workEndTime, location.timeZone)

    return now.after(start) && now.before(end)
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
def getApiEndpoint() { return "https://api.claude.ai/cowork" }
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
