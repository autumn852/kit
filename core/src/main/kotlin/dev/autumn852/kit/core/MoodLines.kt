package dev.autumn852.kit.core

/**
 * Everything the fox says. Low moods are invitations, never blame. Lines are picked by day so the fox
 * doesn't flicker between sentences every time the screen redraws.
 */
object MoodLines {
    private val lines: Map<Mood, List<String>> = mapOf(
        Mood.JOYFUL to listOf(
            "{name} is doing happy little hops. You two are taking such good care of each other.",
            "{name} can't stop wagging. Everything feels just right today.",
            "{name} is glowing. Look at you, looking after both of you.",
        ),
        Mood.CONTENT to listOf(
            "{name} is sitting with you, calm and comfy.",
            "{name} is happy just keeping you company.",
            "{name} gives a slow, sleepy-happy tail swish.",
        ),
        Mood.PECKISH to listOf(
            "{name} keeps glancing at the food bowl. Want to grab a bite together?",
            "A tiny tummy rumble from {name}. Snack time for both of you?",
            "{name} is sniffing around the kitchen. Something to eat sounds nice.",
        ),
        Mood.THIRSTY to listOf(
            "{name} is peeking at the water dish. Shall we both have a drink?",
            "{name} would love a sip of something with you.",
            "{name} nudges the water bowl. A drink for you too?",
        ),
        Mood.SLEEPY to listOf(
            "{name}'s eyes are getting heavy. A little rest would feel good for you both.",
            "{name} is curling up for a moment. Maybe take a break together?",
            "{name} yawns a big fox yawn. Time to pause for a bit?",
        ),
        Mood.RESTLESS to listOf(
            "{name} keeps batting a ball around. Up for a little stroll or a stretch?",
            "{name}'s ears are perked up. A bit of moving around sounds fun.",
            "{name} is bouncing on tiny paws. Want to stretch your legs together?",
        ),
        Mood.COZY to listOf(
            "{name} is curled up in a blanket. Goodnight, sleep well.",
            "{name} is all cozy and quiet. Rest easy.",
            "Shh. {name} is dreaming fox dreams.",
        ),
    )

    fun line(mood: Mood, name: String, seed: Int): String {
        val options = lines.getValue(mood)
        return options[Math.floorMod(seed + mood.ordinal, options.size)].replace("{name}", name)
    }

    fun welcome(name: String, firstTime: Boolean, seed: Int): String {
        val options = if (firstTime) listOf(
            "Hi! I'm {name}. Whenever you take care of yourself, you take care of me too.",
        ) else listOf(
            "Hi again! {name} is so happy to see you. No catching up needed, let's just do the next thing.",
            "There you are! {name} saved you a spot. Missed logs don't matter here.",
            "{name} perks up the moment you open the app. Welcome back, whenever is always fine.",
            "You're back! {name} isn't counting days, only happy ones.",
        )
        return options[Math.floorMod(seed, options.size)].replace("{name}", name)
    }

    /** After she says good night. */
    fun goodnight(name: String, seed: Int): String {
        val options = listOf(
            "{name} is tucked in and fast asleep. Thank you for today. See you tomorrow for a brand new day.",
            "Goodnight! {name} curls up with a happy sigh. Tomorrow is a fresh page.",
            "Shh, {name} is dreaming. Today is done, and you did good. Sleep well.",
        )
        return options[Math.floorMod(seed, options.size)].replace("{name}", name)
    }

    /** The first thing the fox says on a new day, before anything is logged. */
    fun newDay(name: String, hour: Int, seed: Int): String {
        val options = if (hour < 12) listOf(
            "Good morning! It's a brand new day, and {name} is ready for breakfast with you.",
            "Morning! {name} stretches and yawns. A fresh day, just for us.",
            "{name} wakes up wagging. New day, clean slate. Breakfast and a drink?",
        ) else listOf(
            "A brand new day! {name} is happy to start it with you, whenever you're ready.",
            "{name} has been waiting for you. Today's a fresh page. Something to eat or drink?",
        )
        return options[Math.floorMod(seed, options.size)].replace("{name}", name)
    }

    /** Said right after a care action is logged. Every meal gets the same delight, whatever it was. */
    fun reaction(kind: CareKind, name: String, seed: Int): String {
        val options = when (kind) {
            CareKind.MEAL -> listOf("Yum! {name} loved sharing that meal with you.", "Mmm! {name} says thank you.")
            CareKind.SNACK -> listOf("Snack buddies! {name} is pleased.", "A little nibble for both of you.")
            CareKind.WATER -> listOf("Gulp gulp! {name} feels refreshed.", "Ahh. {name} loved that drink.")
            CareKind.REST -> listOf("{name} stretches out happily. Good rest!", "A cozy pause. {name} feels better.")
            CareKind.SLEEP -> listOf("{name} woke up rested and bright-eyed.", "Good sleep! {name} is ready for the day.")
            CareKind.MOVE -> listOf("{name} bounces along with you!", "Zoomies! {name} had so much fun.")
        }
        return options[Math.floorMod(seed, options.size)].replace("{name}", name)
    }

    /** Notification text. Same spirit as the mood lines: an invitation, never a reminder of failure. */
    fun nudge(need: Need, name: String, seed: Int): String {
        val options = when (need) {
            Need.FED -> listOf(
                "{name} is eyeing the food bowl. Something to eat sounds nice.",
                "A little tummy rumble from {name}. Snack time for both of you?",
            )
            Need.WATER -> listOf(
                "{name} is eyeing the water dish. A drink for both of you?",
                "{name} would love a sip of water with you.",
            )
            Need.REST -> listOf(
                "{name} is getting sleepy. A short break would feel good for you both.",
                "{name} is curling up for a moment. Want to rest together?",
            )
            Need.PLAY -> listOf(
                "{name} is batting a ball around. Up for a little stretch?",
                "{name} wants to stretch those legs. A short walk together?",
            )
        }
        return options[Math.floorMod(seed, options.size)].replace("{name}", name)
    }
}
