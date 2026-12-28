// Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — DosCom-Vernux v1.0.0 (https://github.com/DeVenLucaz/DosCom)
// Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
package com.devenlucaz.doscom.vernux

/**
 * Built-in catalog of deterministic DosCom-Vernux intents covering all 4 domains:
 * Creature & Mood (`ALIVE`+), Phone Mini-Tools (`AWAKE`+), Screen Navigation (`AWARE`),
 * and DosCom Recipes (`AWAKE`+ / mode-safe steps).
 */
object DosComIntentCatalog {

    val PATTERNS: List<IntentPattern> = listOf(
        // -------------------------------------------------------------------
        // 1. Creature & Mood Actions (ALIVE+)
        // -------------------------------------------------------------------
        IntentPattern(
            id = "creature_nap",
            domain = IntentDomain.CREATURE,
            triggers = listOf(
                "take a nap", "go to sleep", "sleep now", "nap time", "bedtime nap",
                "rest now", "lie down", "so ja", "soja", "neend"
            ),
            label = "Take a nap",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "ALIVE",
            description = "Curly side-sleep nap with closed eyes and floating Zzz",
            example = "take a nap",
            brainOutputIndex = 1
        ),
        IntentPattern(
            id = "creature_wake",
            domain = IntentDomain.CREATURE,
            triggers = listOf(
                "wake up", "get up", "rise and shine", "uth ja", "uthja", "stop sleeping"
            ),
            label = "Wake up",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "ALIVE",
            description = "Wakes DosCom back up from sleep",
            example = "wake up",
            brainOutputIndex = 4
        ),
        IntentPattern(
            id = "creature_sword",
            domain = IntentDomain.CREATURE,
            triggers = listOf(
                "grab your sword", "draw sword", "sword fight", "play sword", "knight mode",
                "talwar", "sword"
            ),
            label = "Grab your sword",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "ALIVE",
            description = "Equips the cardboard sword and does a brave chop",
            example = "grab your sword",
            brainOutputIndex = 18
        ),
        IntentPattern(
            id = "creature_fish",
            domain = IntentDomain.CREATURE,
            triggers = listOf(
                "go fishing", "fish now", "grab fishing rod", "catch a fish", "fishing"
            ),
            label = "Go fishing",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "ALIVE",
            description = "Pulls out the fishing rod to cast and reel in",
            example = "go fishing",
            brainOutputIndex = 15
        ),
        IntentPattern(
            id = "creature_book",
            domain = IntentDomain.CREATURE,
            triggers = listOf(
                "read a book", "grab your book", "story time", "study with me", "read book"
            ),
            label = "Read a book",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "ALIVE",
            description = "Sits down quietly with its cutout book",
            example = "read a book",
            brainOutputIndex = 20
        ),
        IntentPattern(
            id = "creature_explore",
            domain = IntentDomain.CREATURE,
            triggers = listOf(
                "find treasure", "go exploring", "treasure hunt", "magnifying glass",
                "treasure map", "look for gems"
            ),
            label = "Go treasure hunting",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "ALIVE",
            description = "Searches with the magnifying glass or treasure map",
            example = "go exploring",
            brainOutputIndex = 17
        ),
        IntentPattern(
            id = "creature_wave",
            domain = IntentDomain.CREATURE,
            triggers = listOf(
                "wave", "say hi", "wave hello", "say hello", "cheer", "celebrate", "dance"
            ),
            label = "Wave or cheer",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "ALIVE",
            description = "Playful wave or celebratory cheer animation",
            example = "wave hello",
            brainOutputIndex = 5
        ),
        IntentPattern(
            id = "creature_peekaboo",
            domain = IntentDomain.CREATURE,
            triggers = listOf(
                "peek a boo", "peekaboo", "hide and seek", "play peek", "peek edge"
            ),
            label = "Play peek-a-boo",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "ALIVE",
            description = "Hides behind the screen edge and peeks one glowing eye out until tapped",
            example = "peek a boo",
            brainOutputIndex = 14
        ),
        IntentPattern(
            id = "creature_chase",
            domain = IntentDomain.CREATURE,
            triggers = listOf(
                "chase my finger", "play chase", "follow my finger", "catch my finger", "mini game"
            ),
            label = "Chase my finger",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "ALIVE",
            description = "Starts a 15-second bottom-bezel finger chase mini-game",
            example = "chase my finger",
            brainOutputIndex = 11
        ),
        IntentPattern(
            id = "creature_twin",
            domain = IntentDomain.CREATURE,
            triggers = listOf(
                "summon twin", "buddy twin", "spawn twin", "make a twin", "twin easter egg", "clone yourself"
            ),
            label = "Buddy twin (20s)",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "ALIVE",
            description = "Spawns a tiny temporary twin buddy for ~20s that high-fives and pops away",
            example = "summon twin",
            brainOutputIndex = 5
        ),
        IntentPattern(
            id = "creature_switch_mode",
            domain = IntentDomain.CREATURE,
            triggers = listOf(
                "switch mode", "change mode", "next mode", "cycle mode",
                "alive mode", "awake mode", "aware mode",
                "switch to alive", "switch to awake", "switch to aware",
                "switch to {mode}"
            ),
            label = "Switch mode",
            baseSafety = SafetyTier.YELLOW_CONFIRM,
            minModeName = "ALIVE",
            hasSlots = true,
            description = "Cycles between ALIVE, AWAKE, and AWARE (or jumps to a named mode)",
            example = "switch mode to aware"
        ),
        IntentPattern(
            id = "creature_quiet_on",
            domain = IntentDomain.CREATURE,
            triggers = listOf(
                "stay quiet here", "stay quiet", "quiet mode", "be quiet",
                "hush", "shh", "dont bother me", "chup", "shant", "silence"
            ),
            label = "Stay quiet here",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "ALIVE",
            description = "Learns to stay subtle and quiet in the current app category",
            example = "stay quiet here",
            brainOutputIndex = 21
        ),
        IntentPattern(
            id = "creature_quiet_off",
            domain = IntentDomain.CREATURE,
            triggers = listOf(
                "unmute", "talk again", "not quiet", "be loud", "come back",
                "normal mode", "playful again", "stop being quiet"
            ),
            label = "Exit quiet mode",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "ALIVE",
            description = "Clears quiet mode for the current app category",
            example = "talk again",
            brainOutputIndex = 5
        ),
        IntentPattern(
            id = "creature_treasures",
            domain = IntentDomain.CREATURE,
            triggers = listOf(
                "show me treasures", "my treasures", "show treasures", "list discoveries",
                "treasure collection", "open toybox discoveries"
            ),
            label = "Show treasures",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "ALIVE",
            description = "Shows the ToyBox discoveries DosCom has collected with you",
            example = "show me treasures",
            brainOutputIndex = 17
        ),
        IntentPattern(
            id = "creature_help",
            domain = IntentDomain.CREATURE,
            triggers = listOf(
                "what can you do", "help", "commands", "cheat sheet",
                "show commands", "what can i tell you", "vernux help"
            ),
            label = "Show commands",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "ALIVE",
            description = "Lists quick offline commands you can give DosCom",
            example = "what can you do"
        ),
        IntentPattern(
            id = "creature_learned",
            domain = IntentDomain.CREATURE,
            triggers = listOf(
                "learned phrases", "what have you learned", "my slang", "my style",
                "brain status", "vernux stats", "memory stats"
            ),
            label = "Show learned memory",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "ALIVE",
            description = "Shows learned phrases, talking style, and Spark Core lessons",
            example = "learned phrases"
        ),
        IntentPattern(
            id = "creature_dance",
            domain = IntentDomain.CREATURE,
            triggers = listOf(
                "dance", "start dancing", "music dance", "groove", "party vibe", "chill vibe",
                "nacho", "naach", "dance for me", "vibe check"
            ),
            label = "Dance mix",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "ALIVE",
            hasSlots = true,
            description = "Boombox out + non-repeating mix of taught dance moves & music notes",
            example = "dance"
        ),
        IntentPattern(
            id = "creature_stop_dance",
            domain = IntentDomain.CREATURE,
            triggers = listOf(
                "stop dancing", "stop dance", "pause dance", "stop music dance"
            ),
            label = "Stop dancing",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "ALIVE",
            description = "Stops active dance choreography and puts away the boombox",
            example = "stop dancing"
        ),
        IntentPattern(
            id = "creature_teach_dance",
            domain = IntentDomain.CREATURE,
            triggers = listOf(
                "teach dance {steps}", "learn dance {steps}", "dance moves {steps}", "mix dance {steps}"
            ),
            label = "Teach dance combo",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "ALIVE",
            hasSlots = true,
            description = "Teaches DosCom your custom dance step combo (spin, shuffle, jump, wave, kick, robot, hype)",
            example = "teach dance spin shuffle wave"
        ),
        IntentPattern(
            id = "creature_magic_trick",
            domain = IntentDomain.CREATURE,
            triggers = listOf(
                "do a magic trick", "magic trick", "cast a spell", "do magic", "abracadabra", "magic show"
            ),
            label = "Magic trick",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "ALIVE",
            description = "Performs a 3-step glowing cosmic spell ritual with floating magic sparks",
            example = "do a magic trick"
        ),
        IntentPattern(
            id = "creature_knight_fight",
            domain = IntentDomain.CREATURE,
            triggers = listOf(
                "knight mode", "sword trick", "fight", "show fight", "sparring", "sword combo"
            ),
            label = "Knight combo",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "ALIVE",
            description = "Equips toy sword and performs a jump-chop, slash & kick trick combo",
            example = "knight mode"
        ),
        IntentPattern(
            id = "creature_party_time",
            domain = IntentDomain.CREATURE,
            triggers = listOf(
                "party time", "throw a party", "celebrate", "party mode"
            ),
            label = "Party time",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "ALIVE",
            description = "Party hat + horn + confetti explosion + upbeat dance groove",
            example = "party time"
        ),
        IntentPattern(
            id = "creature_play_dead",
            domain = IntentDomain.CREATURE,
            triggers = listOf(
                "play dead", "faint", "dramatic flop", "knockout", "pretend dead"
            ),
            label = "Play dead gag",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "ALIVE",
            description = "Dramatic playful flop gag before hopping right back up",
            example = "play dead"
        ),

        // -------------------------------------------------------------------
        // 2. Phone Mini-Tools (AWAKE+)
        // -------------------------------------------------------------------
        IntentPattern(
            id = "tool_torch_on",
            domain = IntentDomain.TOOL,
            triggers = listOf(
                "flashlight on", "turn on flashlight", "torch on", "turn on torch",
                "lights on", "batti jala", "batti on", "flashlight", "torch"
            ),
            label = "Turn flashlight on",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "AWAKE",
            description = "Turns on the rear camera flashlight",
            example = "torch on"
        ),
        IntentPattern(
            id = "tool_torch_off",
            domain = IntentDomain.TOOL,
            triggers = listOf(
                "flashlight off", "turn off flashlight", "torch off", "turn off torch",
                "lights off", "batti band", "batti off", "light band"
            ),
            label = "Turn flashlight off",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "AWAKE",
            description = "Turns off the rear camera flashlight",
            example = "torch off"
        ),
        IntentPattern(
            id = "tool_battery",
            domain = IntentDomain.TOOL,
            triggers = listOf(
                "battery check", "check battery", "battery level", "battery status",
                "how much battery", "charge level", "battery", "power left"
            ),
            label = "Check battery",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "AWAKE",
            description = "Checks battery percentage and charging status",
            example = "battery check"
        ),
        IntentPattern(
            id = "tool_timer",
            domain = IntentDomain.TOOL,
            triggers = listOf(
                "set timer {minutes}", "timer {minutes}", "timer for {minutes}",
                "countdown {minutes}", "remind me in {minutes}", "set a timer"
            ),
            label = "Set timer",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "AWAKE",
            hasSlots = true,
            description = "Starts an Android clock timer for the requested duration",
            example = "timer 10 min"
        ),
        IntentPattern(
            id = "tool_alarm",
            domain = IntentDomain.TOOL,
            triggers = listOf(
                "set alarm {time}", "alarm {time}", "wake me at {time}", "alarm for {time}"
            ),
            label = "Set alarm",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "AWAKE",
            hasSlots = true,
            description = "Opens an Android alarm preset for the requested time",
            example = "alarm 7:30 am"
        ),
        IntentPattern(
            id = "tool_open_app",
            domain = IntentDomain.TOOL,
            triggers = listOf(
                "open {app}", "launch {app}", "start {app}", "open app {app}", "kholo {app}"
            ),
            label = "Open app",
            baseSafety = SafetyTier.YELLOW_CONFIRM,
            minModeName = "AWAKE",
            hasSlots = true,
            description = "Asks to confirm, then launches an installed app by name",
            example = "open youtube"
        ),
        IntentPattern(
            id = "tool_math",
            domain = IntentDomain.TOOL,
            triggers = listOf(
                "calculate {expr}", "calc {expr}", "compute {expr}", "solve {expr}", "math {expr}"
            ),
            label = "Offline math",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "AWAKE",
            hasSlots = true,
            description = "Evaluates arithmetic and percentages offline",
            example = "calculate 25% of 480"
        ),
        IntentPattern(
            id = "tool_copy_otp",
            domain = IntentDomain.TOOL,
            triggers = listOf(
                "copy otp", "grab otp", "read otp", "get otp", "otp copy"
            ),
            label = "Copy OTP from screen",
            baseSafety = SafetyTier.YELLOW_CONFIRM,
            minModeName = "AWAKE",
            isSensitiveDataCopy = true,
            description = "Reads visible OCR/screen text locally and copies a 4–8 digit code after confirm",
            example = "copy otp"
        ),
        IntentPattern(
            id = "tool_copy_screen",
            domain = IntentDomain.TOOL,
            triggers = listOf(
                "copy screen", "copy text", "copy screen text", "ocr copy", "grab text", "read and copy"
            ),
            label = "Copy screen text",
            baseSafety = SafetyTier.YELLOW_CONFIRM,
            minModeName = "AWAKE",
            isSensitiveDataCopy = true,
            description = "Extracts visible text locally via OCR and copies it after confirm",
            example = "copy screen text"
        ),
        IntentPattern(
            id = "tool_read_screen",
            domain = IntentDomain.TOOL,
            triggers = listOf(
                "read screen", "what do you see", "read this", "looking at", "scan screen"
            ),
            label = "Read screen",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "AWAKE",
            description = "Reads a short snippet of visible text locally without copying",
            example = "read screen"
        ),

        // -------------------------------------------------------------------
        // 3. Screen Navigation (AWARE)
        // -------------------------------------------------------------------
        IntentPattern(
            id = "screen_scroll_down",
            domain = IntentDomain.SCREEN,
            triggers = listOf(
                "scroll down", "swipe down", "page down", "next page", "go down", "niche scroll"
            ),
            label = "Scroll down",
            baseSafety = SafetyTier.YELLOW_CONFIRM,
            minModeName = "AWARE",
            isAutomatedScreenAction = true,
            description = "Scrolls the active screen downward (blocked in protected apps)",
            example = "scroll down"
        ),
        IntentPattern(
            id = "screen_scroll_up",
            domain = IntentDomain.SCREEN,
            triggers = listOf(
                "scroll up", "swipe up", "page up", "go up", "upar scroll"
            ),
            label = "Scroll up",
            baseSafety = SafetyTier.YELLOW_CONFIRM,
            minModeName = "AWARE",
            isAutomatedScreenAction = true,
            description = "Scrolls the active screen upward (blocked in protected apps)",
            example = "scroll up"
        ),
        IntentPattern(
            id = "screen_back",
            domain = IntentDomain.SCREEN,
            triggers = listOf(
                "go back", "press back", "navigate back", "back", "piche jao"
            ),
            label = "Go back",
            baseSafety = SafetyTier.YELLOW_CONFIRM,
            minModeName = "AWARE",
            isAutomatedScreenAction = true,
            description = "Triggers Android Back navigation (blocked in protected apps)",
            example = "go back"
        ),
        IntentPattern(
            id = "screen_home",
            domain = IntentDomain.SCREEN,
            triggers = listOf(
                "go home", "home screen", "press home", "take me home"
            ),
            label = "Go home",
            baseSafety = SafetyTier.YELLOW_CONFIRM,
            minModeName = "AWARE",
            isAutomatedScreenAction = true,
            description = "Navigates to the phone Home screen",
            example = "go home"
        ),
        IntentPattern(
            id = "screen_find",
            domain = IntentDomain.SCREEN,
            triggers = listOf(
                "find {target}", "locate {target}", "where is {target}", "show me {target}"
            ),
            label = "Find on screen",
            baseSafety = SafetyTier.GREEN_AUTO,
            minModeName = "AWAKE",
            hasSlots = true,
            description = "Points directly to text or an icon on screen using Accessibility or OCR",
            example = "find search"
        ),

        // -------------------------------------------------------------------
        // 4. DosCom Recipes (multi-step routines)
        // -------------------------------------------------------------------
        IntentPattern(
            id = "recipe_focus",
            domain = IntentDomain.RECIPE,
            triggers = listOf(
                "focus mode", "study mode", "deep work", "work mode", "start focus"
            ),
            label = "Focus mode",
            baseSafety = SafetyTier.YELLOW_CONFIRM,
            minModeName = "ALIVE",
            hasSlots = false,
            description = "Quiet mode here + calm AWAKE visual + optional 25m focus timer",
            example = "focus mode",
            recipeSteps = listOf("quiet_on", "mode_awake", "book_pose", "timer_25")
        ),
        IntentPattern(
            id = "recipe_bedtime",
            domain = IntentDomain.RECIPE,
            triggers = listOf(
                "bedtime", "goodnight", "good night", "night mode", "sleep routine", "time for bed"
            ),
            label = "Bedtime routine",
            baseSafety = SafetyTier.YELLOW_CONFIRM,
            minModeName = "ALIVE",
            hasSlots = false,
            description = "Torch off + quiet mode + cozy side-sleep nap",
            example = "bedtime",
            recipeSteps = listOf("torch_off", "quiet_on", "nap")
        ),
        IntentPattern(
            id = "recipe_dev_ai",
            domain = IntentDomain.RECIPE,
            triggers = listOf(
                "dev mode", "ai mode", "dev ai mode", "coding mode", "hacker mode"
            ),
            label = "Dev / AI mode",
            baseSafety = SafetyTier.YELLOW_CONFIRM,
            minModeName = "ALIVE",
            hasSlots = false,
            description = "Switches to AWARE 3D mode + unmutes + battery check",
            example = "dev mode",
            recipeSteps = listOf("quiet_off", "mode_aware", "battery")
        )
    )

    private val BY_ID: Map<String, IntentPattern> = PATTERNS.associateBy { it.id }

    fun findById(id: String): IntentPattern? = BY_ID[id]

    fun formatCheatSheet(crisp: Boolean = false): String {
        return if (crisp) {
            "Commands: dance · teach dance spin jump · party time · magic trick · knight mode · play dead · nap · sword · fish · peekaboo · chase my finger · twin · quiet · mode · torch on/off · battery · timer 10m · open <app> · calc 25% of 480 · copy otp · scroll down · find <word> · focus mode · bedtime"
        } else {
            buildString {
                appendLine("Try telling me:")
                appendLine("• Shows & Dance: dance, teach dance spin shuffle wave, party time, magic trick, knight mode, play dead")
                appendLine("• Creature & Play: nap, sword, fishing, peek a boo, chase my finger, summon twin, quiet, switch mode")
                appendLine("• Tools: torch on/off, battery, timer 10 min, open YouTube, 25% of 480, copy otp")
                appendLine("• Screen: scroll down, go back, find search")
                append("• Recipes: focus mode, bedtime, dev mode")
            }
        }
    }
}
