# Kit: a fox who helps you take care of yourself

Working name: **Kit** (a baby fox is a kit). The app name is a placeholder. Dawn names her fox herself
during onboarding.

## The idea in one line

Caring for the fox and caring for yourself are the same action. Every time Dawn eats, drinks water,
rests or moves, the fox gets the same thing, and shows it.

## Principles

1. **Gentle, never guilt.** The fox can get sleepy, peckish or thirsty. It never gets sick, sad, hurt,
   runs away or dies. Coming back after a gap gets a happy "welcome back", never a broken streak.
2. **Care, not restriction.** Eating is always good for the fox. Every meal is celebrated the same way.
   No food is graded good or bad, no red numbers, no "over budget".
3. **Numbers are optional.** Calories and macros from photos are plain information, and a setting
   hides them completely.
4. **Logging is easier than skipping.** A meal can be logged with a photo or with one tap and no photo.
   Water, rest and movement are one tap each, with Undo. Everything counts fully for the fox.
5. **Progress is never taken away.** Warmth (the fox's affection) only goes up and unlocks cosmetic
   accessories.
6. **Intuitive first.** Three tabs (Fox, Today, Settings), big buttons, plain words, no menus inside
   menus. Anything Dawn needs daily is one tap from the Fox tab.

## Onboarding: a short, warm conversation

No sales pitch, no paywall-style screens, no "your personalized plan is ready" funnel. It reads like
the fox asking a few friendly questions, one per screen, each answerable with a tap or in her own words.

1. **Hello.** "Hi! I'm a little fox, and I'd love to keep you company. What should I call myself?"
   Name field with a few suggestions (Maple, Ember, Juniper, Biscuit). Small link at the bottom:
   "Setting this up for someone? Add the Claude key", for Autumn.
2. **Meals.** "On a good day, how often do you like to eat?" Chips: 2 meals, 3 meals,
   3 meals and snacks, "It's all over the place". Or a text box: "Or tell me in your own words".
3. **Water.** "How's water going for you lately?" Chips: "I forget a lot", "A few glasses",
   "Pretty good". Or own words.
4. **Rest.** "Do you get to take breaks during the day?" Chips: "Rarely", "Sometimes", "Usually".
5. **Movement.** "Any kind of moving you enjoy? Walks, stretching, dancing in the kitchen all count."
   Chips plus own words.
6. **Numbers.** "Want to see calories and nutrients when you log food, or keep it simple with just me?"
   Chips: "Show me the numbers", "Keep it simple". If numbers: "Is there a daily calorie or protein
   number you're aiming for? It's fine to skip this."
7. **Nudges.** "Want me to give you a gentle nudge when I'm hungry or thirsty? Never at night, and never
   more than three a day." Yes asks Android for notification permission right then (Android 13 and newer).
8. **Here's our plan.** The fox turns her answers into small daily goals in plain words
   ("3 meals and a snack, 6 glasses of water, 2 short breaks, 1 bit of movement") with plus and minus
   buttons on each, and a "Sounds good" button. Goals can be changed any time in Settings.

When she types in her own words, Claude turns the answers into goals. With no key or no connection,
the chips and a simple built-in reader of numbers fill the goals instead, so onboarding never blocks.

## The fox's needs

Four meters, 0 to 100, one per kind of care. Each drifts down slowly during waking hours and is refilled
by the matching care action. The rates come from Dawn's goals: if her goal is G times a day across 16
waking hours, each action refills 50 and the drift is 50 x G / 16 per hour, so keeping roughly to her
goals keeps the fox happy, and an extra glass of water is never "too much".

| Need  | Refilled by          | Default goal  | Refill        |
|-------|----------------------|---------------|---------------|
| Fed   | Meal (snack = half)  | 3 a day       | 50 (snack 25) |
| Water | Any drink            | 6 a day       | 50 x credit   |
| Rest  | Break (sleep = full) | 2 a day       | 50 (sleep 100)|
| Play  | Movement             | 1 a day       | 50            |

Drift pauses at night (11 PM to 7 AM), so the fox is never hungry first thing in the morning just because
Dawn slept. Meters never go below 10. They are computed from the event log, not stored, so they are always
consistent and testable.

Drinks: plain water and sparkling water count as a full glass, Coke Zero 90 percent, coffee or tea three
quarters, anything else half. Each credit can be changed in Settings. Water is one tap; the other drinks are one tap
each in a row under the care buttons. The fox treats every drink as care.

## Moods (what Dawn sees)

| Mood     | When                                  | How the fox looks                           |
|----------|---------------------------------------|---------------------------------------------|
| Joyful   | All needs 70 or more                  | Little hops, fast tail wag, sparkles, blush |
| Content  | Nothing below 35                      | Sitting, slow tail sway, soft smile         |
| Peckish  | Fed is lowest and below 35            | Looking at an empty bowl                    |
| Thirsty  | Water is lowest and below 35          | Looking at the water dish                   |
| Sleepy   | Rest is lowest and below 35           | Eyes closed, drooping ears, floating "z"    |
| Restless | Play is lowest and below 35           | Ears perked, a ball beside it               |
| Cozy     | Night hours                           | Curled up, eyes closed, calm                |

Low moods are written as invitations ("Maple keeps glancing at the food bowl. Want to grab a bite
together?"), never as blame.

## Gentle nudges

Optional notifications from the fox, chosen during onboarding and switchable in Settings. A background
check runs about every two hours on the phone (no network, no Claude). It sends a nudge only when:

- it's between 9 AM and 9 PM,
- fewer than three nudges went out today and the last was at least three hours ago,
- a need is below 35 and she hasn't logged that kind of care in the last two hours,
- she has logged something in the last three days (if she's away, the fox stops asking until she's back).

The text is an invitation in the fox's voice ("Maple is eyeing the water dish. A glass for both of you?").
Tapping it opens the Fox tab.

## Warmth and accessories

Each care action gives warmth: meal 10, snack 6, water 3, rest 6, move 8. Warmth never decreases.
Unlocks: red scarf (50), flower crown (150), tiny backpack (300), star cloak (600), golden bell (1000).
Dawn can switch accessories on and off from the Fox tab.

## Screens

1. **Onboarding** (first launch only), above.
2. **Fox tab**: the fox, big, with its mood line. Four need bubbles. Four big buttons: Meal, Water,
   Rest, Move. Water, Rest and Move log instantly with an Undo. Meal opens the meal screen.
3. **Meal screen**: Take photo, Choose photo, or Just log it (meal or snack). With a photo, Claude
   estimates name, calories, protein, carbs and fat; every field is editable before saving.
4. **Today tab**: today's care with times, meal photos and estimates, progress toward goals in plain
   words. Totals only if numbers are on. Long press to delete a mistake.
5. **Settings tab**: fox name, goals, numbers on or off, accessories, Claude key (encrypted on the phone),
   export all data to a file.

## Performance budget (Moto G Power, Galaxy A03)

Both are 720p phones with low-end 12 nm chips (Helio G37 or Unisoc T606 class) and 3 to 4 GB of RAM,
launched on Android 11. Targets:

- Cold start to an interactive Fox tab in under 2 seconds on the A03.
- Release build with R8 (code shrinking and optimization) and the profile installer, so the baseline
  profiles that ship inside Compose apply on install. A debug build is noticeably slower on these phones,
  so the APK we install is the release build.
- The fox is drawn with simple vector shapes on one Canvas and animated with at most three animated
  values (breathing, tail, blink). No images, no particle systems, no Lottie.
- No work on the main thread: database and network on background dispatchers.
- Photos are decoded at reduced size (never the full 13 to 50 MP bitmap in memory), scaled to at most
  1024 px and compressed to JPEG before upload. Stored copies are the same small file.
- Lists use lazy layouts with stable keys; images in lists are thumbnails.
- minSdk 26 (Android 8), targetSdk 35. Both phones are covered with room to spare.

## Technical shape

- Kotlin, Jetpack Compose, Material 3.
- `:core` pure Kotlin module: fox engine (needs, moods, warmth), goals, onboarding answer reader, Claude
  client (meal estimates and goal parsing), export model. Unit tested on the JVM.
- `:app` Android module: Room database of care events, DataStore for settings and goals, Android Keystore
  encryption for the API key, Compose UI, the fox drawn in Compose Canvas (original art).
- Claude: official Anthropic Java SDK, model `claude-sonnet-5-6`, low effort, JSON schema structured
  output. About 1 US cent per meal photo. No server; the phone calls the API directly.
- Build: GitHub Actions builds the signed release APK on every push to `main`. A fixed signing key means
  each new build installs over the old one without losing data.

## Not in version 1 (ideas for later)

Weekly insights, fasting timer, weight, home-screen widget, more fox
animations and outfits.

## Each day starts fresh (Dec 27)
At local midnight the fox's meters go back to a morning baseline (rested, ready for breakfast and a
drink) and only that day's care fills them. Until the first log of the day the fox says a "new day"
hello. Yesterday's logs stay in history, the 7-day balance and the weekly recap. The app re-reads the
clock whenever it is opened or resumed, and ticks on each minute boundary while open.

## Day boundary and bedtime (Dec 29)
A day runs 4 AM to 4 AM local time (DayClock), so late-night snacks count toward the evening. "Good night,
{fox}" (Fox tab in the evening, and the Rest sheet) logs a sleep, puts the fox to sleep and closes the
day: anything logged after it starts the next day. The fox stays asleep until a log, daytime the next
day, or ten hours. Today, the fox, the 7-day balance and the recap all use the same days.
