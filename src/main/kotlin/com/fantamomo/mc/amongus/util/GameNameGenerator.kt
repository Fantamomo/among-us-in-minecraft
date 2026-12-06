package com.fantamomo.mc.amongus.util

import kotlin.random.Random

/**
 * Generates random, human-readable names for a [com.fantamomo.mc.amongus.game.Game],
 * e.g. `"Sneaky Comet"`, `"Haunted Lantern"` or `"Salty Kraken"`.
 *
 * Names are built from themes. Each theme has its own adjectives and nouns, so the words of a name
 * always fit together. A set of [generalAdjectives] can be combined with the nouns of every theme.
 *
 * Every theme deliberately contains a good amount of short words, so there are still plenty of names
 * when the length is limited (around 13,000 names with at most 13 characters, around 20,000 in total).
 *
 * @author Claude Code with Opus 5.5 (prompted by Fantamomo)
 * @since 2.7-SNAPSHOT
 */
object GameNameGenerator {
    /** Adjectives that fit with the nouns of every theme. */
    private val generalAdjectives = listOf(
        "Sneaky", "Silent", "Shady", "Suspicious", "Brave", "Clever", "Lucky", "Mighty",
        "Quiet", "Swift", "Tiny", "Wild", "Wobbly", "Sleepy", "Grumpy", "Jolly",
        "Curious", "Fearless", "Lonely", "Restless", "Mysterious", "Nervous", "Sly", "Bold",
        "Clumsy", "Cunning", "Daring", "Fuzzy", "Gentle", "Humble", "Loyal", "Proud",
        "Odd", "Shy", "Mad", "Lazy", "Silly", "Zany", "Wise", "Crazy",
        "Noisy", "Fancy", "Merry", "Happy"
    )

    private class Theme(adjectives: List<String>, nouns: List<String>) {
        /** Names built from this theme's own adjectives. */
        val ownNames: List<String> = combine(adjectives, nouns)

        /** Names built from the [generalAdjectives]. */
        val generalNames: List<String> = combine(generalAdjectives, nouns)

        private fun combine(adjectives: List<String>, nouns: List<String>): List<String> =
            adjectives.flatMap { adjective ->
                nouns.filterNot { isRepetitive(adjective, it) }.map { noun -> "$adjective $noun" }
            }.distinct()

        /** Filters out names like `"Snowy Snow"` or `"Polar Polar Bear"`. */
        private fun isRepetitive(adjective: String, noun: String): Boolean =
            noun.split(' ').any { word ->
                adjective.startsWith(word, ignoreCase = true) || word.startsWith(adjective, ignoreCase = true)
            }
    }

    private val themes = listOf(
        // Space
        Theme(
            adjectives = listOf(
                "Cosmic", "Stellar", "Orbital", "Lunar", "Solar", "Galactic", "Astral", "Celestial",
                "Interstellar", "Gravity-Free", "Starlit", "Zero-G", "Starry", "Dark", "Far", "Void"
            ),
            nouns = listOf(
                "Comet", "Nebula", "Rocket", "Asteroid", "Satellite", "Galaxy", "Meteor", "Orbit",
                "Station", "Shuttle", "Astronaut", "Voyager", "Pulsar", "Quasar", "Nova", "Eclipse",
                "Moon", "Planet", "Starship", "Probe", "Cosmonaut", "Supernova", "Black Hole", "Spacewalk",
                "Star", "Mars", "Sun", "Orb", "Rover", "Alien", "UFO", "Venus", "Pluto", "Lander"
            )
        ),
        // Spaceship / sci-fi machinery
        Theme(
            adjectives = listOf(
                "Electric", "Rusty", "Overloaded", "Leaking", "Humming", "Flickering", "Broken", "Glitchy",
                "Turbo", "Nuclear", "Magnetic", "Robotic", "Hot", "Busted", "Steel", "Chrome", "Wired", "Sparky"
            ),
            nouns = listOf(
                "Reactor", "Airlock", "Engine", "Vent", "Wire", "Circuit", "Generator", "Console",
                "Thruster", "Hatch", "Scanner", "Shield", "Oxygen Tank", "Fuel Cell", "Antenna", "Droid",
                "Cockpit", "Hangar", "Laser", "Navigator", "Gear", "Bolt", "Valve", "Pipe", "Fuse", "Lever",
                "Robot", "Panel"
            )
        ),
        // Spooky
        Theme(
            adjectives = listOf(
                "Haunted", "Cursed", "Ghostly", "Eerie", "Creepy", "Shadowy", "Spooky", "Wicked",
                "Midnight", "Hollow", "Grim", "Sinister", "Gloomy", "Pale", "Undead", "Bony", "Dread"
            ),
            nouns = listOf(
                "Ghost", "Phantom", "Lantern", "Raven", "Crypt", "Specter", "Skeleton", "Pumpkin",
                "Witch", "Werewolf", "Vampire", "Graveyard", "Candle", "Cauldron", "Bat", "Owl",
                "Mansion", "Shadow", "Banshee", "Zombie", "Ghoul", "Tomb", "Coffin", "Mummy", "Crow",
                "Imp", "Wraith", "Fang"
            )
        ),
        // Ocean / pirates
        Theme(
            adjectives = listOf(
                "Salty", "Sunken", "Stormy", "Coral", "Drifting", "Deep-Sea", "Tidal", "Foamy",
                "Shipwrecked", "Seasick", "Briny", "Turquoise", "Rogue", "Blue", "Soggy", "Wavy"
            ),
            nouns = listOf(
                "Kraken", "Pirate", "Anchor", "Captain", "Parrot", "Treasure", "Lighthouse", "Harbor",
                "Octopus", "Shark", "Mermaid", "Compass", "Galleon", "Seagull", "Jellyfish", "Whale",
                "Lagoon", "Reef", "Buccaneer", "Sailor", "Crab", "Squid", "Ship", "Wave", "Eel", "Clam",
                "Dock", "Cove", "Mast", "Pearl"
            )
        ),
        // Fantasy / medieval
        Theme(
            adjectives = listOf(
                "Enchanted", "Royal", "Ancient", "Mystic", "Legendary", "Arcane", "Noble", "Forgotten",
                "Crystal", "Golden", "Silver", "Runic", "Magic", "Elder", "Holy", "Elven", "Fabled"
            ),
            nouns = listOf(
                "Dragon", "Wizard", "Knight", "Castle", "Goblin", "Unicorn", "Phoenix", "Griffin",
                "Sorcerer", "Dungeon", "Potion", "Crown", "Sword", "Troll", "Elf", "Dwarf",
                "Kingdom", "Throne", "Spellbook", "Jester", "Orc", "Gnome", "Mage", "Bard", "Wand",
                "Relic", "Ogre", "Fairy"
            )
        ),
        // Nature / forest
        Theme(
            adjectives = listOf(
                "Mossy", "Leafy", "Blooming", "Misty", "Rainy", "Sunny", "Thorny", "Wild-Grown",
                "Autumn", "Evergreen", "Muddy", "Windy", "Green", "Wooden", "Shaggy", "Verdant"
            ),
            nouns = listOf(
                "Fox", "Badger", "Oak", "Willow", "Mushroom", "Meadow", "Hedgehog", "Squirrel",
                "Bear", "Wolf", "Deer", "Fern", "Acorn", "Beetle", "Firefly", "River",
                "Waterfall", "Canyon", "Boulder", "Thunderstorm", "Moth", "Frog", "Elk", "Lynx", "Hare",
                "Pine", "Toad"
            )
        ),
        // Winter / ice
        Theme(
            adjectives = listOf(
                "Frozen", "Icy", "Snowy", "Frosty", "Chilly", "Glacial", "Arctic", "Polar",
                "Shivering", "Wintry", "Snowbound", "Crisp", "Cold", "Numb", "White", "Frigid", "Cozy"
            ),
            nouns = listOf(
                "Penguin", "Snowman", "Iceberg", "Igloo", "Yeti", "Snowflake", "Blizzard", "Glacier",
                "Walrus", "Polar Bear", "Icicle", "Sled", "Avalanche", "Mitten", "Husky", "Seal",
                "Frost", "Snow", "Ice", "Ski", "Moose", "Sleigh", "Fjord", "Tundra"
            )
        ),
        // Desert / heat
        Theme(
            adjectives = listOf(
                "Dusty", "Scorching", "Sandy", "Blazing", "Sunbaked", "Dry", "Burning", "Molten",
                "Fiery", "Smoldering", "Volcanic", "Amber", "Arid", "Parched", "Rocky", "Baked", "Ashen"
            ),
            nouns = listOf(
                "Cactus", "Scorpion", "Camel", "Mirage", "Oasis", "Dune", "Pyramid", "Sphinx",
                "Volcano", "Lizard", "Vulture", "Tumbleweed", "Sandstorm", "Ember", "Coyote", "Rattlesnake",
                "Asp", "Sand", "Mesa", "Jackal", "Lava", "Viper", "Gecko", "Bison"
            )
        ),
        // Food
        Theme(
            adjectives = listOf(
                "Crispy", "Spicy", "Sweet", "Sour", "Crunchy", "Cheesy", "Juicy", "Toasted",
                "Sticky", "Buttery", "Saucy", "Sugary", "Fresh", "Fried", "Tasty", "Zesty", "Minty"
            ),
            nouns = listOf(
                "Pancake", "Waffle", "Muffin", "Pickle", "Taco", "Noodle", "Dumpling", "Burrito",
                "Pretzel", "Cupcake", "Donut", "Nacho", "Meatball", "Croissant", "Potato", "Burger",
                "Cookie", "Marshmallow", "Pudding", "Popcorn", "Bagel", "Pie", "Taffy", "Fudge", "Pizza",
                "Toast", "Bun", "Jam"
            )
        ),
        // Detective / mystery
        Theme(
            adjectives = listOf(
                "Secret", "Undercover", "Masked", "Disguised", "Classified", "Hooded", "Cryptic", "Unknown",
                "Anonymous", "Wanted", "Guilty", "Innocent", "Shifty", "Dodgy", "Covert", "Hidden", "Fake",
                "Coded", "Cloaked"
            ),
            nouns = listOf(
                "Detective", "Spy", "Agent", "Suspect", "Witness", "Alibi", "Clue", "Fingerprint",
                "Magnifier", "Informant", "Culprit", "Riddle", "Cipher", "Dossier", "Accomplice", "Mastermind",
                "Imposter", "Traitor", "Saboteur", "Bystander", "Mole", "Thief", "Snitch", "Crook", "Sleuth",
                "Mask", "Heist", "Case"
            )
        ),
        // Weather / sky
        Theme(
            adjectives = listOf(
                "Thundering", "Cloudy", "Foggy", "Breezy", "Moonlit", "Twilight", "Dawning", "Dusky",
                "Glowing", "Shimmering", "Sparkling", "Radiant", "Hazy", "Damp", "Balmy", "Gusty", "Humid",
                "Bright"
            ),
            nouns = listOf(
                "Cloud", "Lightning", "Tornado", "Hurricane", "Breeze", "Sunrise", "Sunset", "Aurora",
                "Rainbow", "Drizzle", "Hailstorm", "Monsoon", "Cyclone", "Horizon", "Thunderclap", "Zephyr",
                "Rain", "Hail", "Mist", "Gale", "Fog", "Sky", "Storm", "Sleet"
            )
        ),
        // Music
        Theme(
            adjectives = listOf(
                "Funky", "Groovy", "Jazzy", "Rocking", "Melodic", "Off-Key", "Acoustic", "Electric",
                "Rhythmic", "Loud", "Harmonic", "Soulful", "Catchy", "Upbeat", "Mellow", "Snappy", "Bluesy"
            ),
            nouns = listOf(
                "Trumpet", "Drum", "Guitar", "Banjo", "Violin", "Tuba", "Saxophone", "Piano",
                "Harmonica", "Ukulele", "Cello", "Flute", "Tambourine", "Accordion", "Xylophone", "Kazoo",
                "Bass", "Horn", "Harp", "Bongo", "Lute", "Organ", "Gong", "Oboe"
            )
        )
    )

    /** Every possible name without a numeric suffix. */
    private val allNames: List<String> = themes.flatMap { it.ownNames + it.generalNames }.distinct()

    /** The length of the shortest possible name; a smaller `maxLength` can never be satisfied. */
    private val shortestNameLength: Int = allNames.minOf { it.length }

    /**
     * Returns a random name in the form `"<Adjective> <Noun>"`.
     *
     * A theme is chosen at random first, then a name of that theme, so all themes appear equally often,
     * even when [maxLength] filters out most names of some themes.
     *
     * Names contained in [taken] are never returned. If every name that fits into [maxLength] is taken,
     * a numeric suffix is appended (e.g. `"Sneaky Comet 2"`), as long as the result still fits into [maxLength].
     *
     * @param taken names that are already in use and must not be returned
     * @param maxLength the maximum number of characters of the returned name (inclusive)
     * @param random the source of randomness
     * @throws IllegalArgumentException if [maxLength] is shorter than the shortest possible name
     * @throws IllegalStateException if every name that fits into [maxLength] is taken
     */
    fun generate(
        taken: Collection<String> = emptySet(),
        maxLength: Int = Int.MAX_VALUE,
        random: Random = Random
    ): String {
        require(maxLength >= shortestNameLength) {
            "maxLength must be at least $shortestNameLength, but was $maxLength"
        }
        val takenSet = taken as? Set<String> ?: taken.toHashSet()

        fun List<String>.available() = filter { it.length <= maxLength && it !in takenSet }

        val candidates = themes.mapNotNull { theme ->
            val own = theme.ownNames.available()
            val general = theme.generalNames.available()
            if (own.isEmpty() && general.isEmpty()) null else own to general
        }

        if (candidates.isNotEmpty()) {
            val [own, general] = candidates.random(random)
            val pool = when {
                own.isEmpty() -> general
                general.isEmpty() -> own
                random.nextFloat() < GENERAL_ADJECTIVE_CHANCE -> general
                else -> own
            }
            return pool.random(random)
        }

        // every name is taken, fall back to a numeric suffix
        for (base in allNames.filter { it.length < maxLength }.shuffled(random)) {
            var suffix = 2
            while (true) {
                val name = "$base $suffix"
                if (name.length > maxLength) break
                if (name !in takenSet) return name
                suffix++
            }
        }
        throw IllegalStateException("Every game name with at most $maxLength characters is already taken")
    }

    private const val GENERAL_ADJECTIVE_CHANCE = 0.35f
}
