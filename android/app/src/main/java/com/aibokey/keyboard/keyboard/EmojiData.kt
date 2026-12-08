package com.aibokey.keyboard.keyboard

import com.aibokey.keyboard.R

/** One tab of the emoji panel. [emoji] are separated by whitespace so multi-code-point emoji stay whole. */
class EmojiCategory(val icon: String, val nameRes: Int, emoji: String) {
    val emoji: List<String> = emoji.split(Regex("\\s+")).filter { it.isNotEmpty() }
}

/**
 * A curated set of common emoji. The panel leaves out any the device's font cannot draw, so newer emoji
 * here are harmless on older Android versions.
 */
object EmojiData {

    val categories: List<EmojiCategory> = listOf(
        EmojiCategory(
            "😀", R.string.kb_emoji_smileys,
            """
            😀 😃 😄 😁 😆 😅 🤣 😂 🙂 🙃 😉 😊 😇 🥰 😍 🤩 😘 😗 😚 😙 😋 😛 😜 🤪 😝 🤑 🤗 🤭 🤫 🤔
            🤐 🤨 😐 😑 😶 😏 😒 🙄 😬 🤥 😌 😔 😪 🤤 😴 😷 🤒 🤕 🤢 🤮 🤧 🥵 🥶 🥴 😵 🤯 🤠 🥳 😎 🤓
            🧐 😕 😟 🙁 ☹️ 😮 😯 😲 😳 🥺 😦 😧 😨 😰 😥 😢 😭 😱 😖 😣 😞 😓 😩 😫 🥱 😤 😡 😠 🤬 😈
            👿 💀 💩 🤡 👻 👽 🤖 😺 😸 😹 😻 😼 😽 🙀 😿 😾 🙈 🙉 🙊
            👋 🤚 🖐️ ✋ 🖖 👌 🤏 ✌️ 🤞 🤟 🤘 🤙 👈 👉 👆 👇 ☝️ 👍 👎 ✊ 👊 🤛 🤜 👏 🙌 👐 🤲 🤝 🙏 ✍️
            💪 👀 👂 👃 👄 👶 🧒 👦 👧 🧑 👨 👩 🧓 👴 👵 🙅 🙆 💁 🙋 🙇 🤦 🤷 🚶 🏃 💃 🕺 👫 👪
            """,
        ),
        EmojiCategory(
            "🐶", R.string.kb_emoji_animals,
            """
            🐶 🐱 🐭 🐹 🐰 🦊 🐻 🐼 🐨 🐯 🦁 🐮 🐷 🐸 🐵 🐔 🐧 🐦 🐤 🦆 🦅 🦉 🦇 🐺 🐗 🐴 🦄 🐝 🐛 🦋
            🐌 🐞 🐜 🕷️ 🐢 🐍 🦎 🐙 🦑 🦐 🦀 🐡 🐠 🐟 🐬 🐳 🦈 🐊 🐅 🐆 🦓 🦍 🐘 🦏 🐪 🦒 🐃 🐄 🐎 🐖
            🐏 🐑 🐐 🦌 🐕 🐈 🐓 🦃 🕊️ 🐇 🐿️ 🌵 🎄 🌲 🌳 🌴 🌱 🌿 ☘️ 🍀 🍃 🍂 🍁 🌾 🌺 🌻 🌹 🥀 🌷 🌼
            🌸 💐 🍄 🌍 🌙 ⭐ 🌟 ✨ ⚡ 🔥 🌈 ☀️ ⛅ ☁️ 🌧️ ⛈️ ❄️ ☃️ 💧 🌊
            """,
        ),
        EmojiCategory(
            "🍔", R.string.kb_emoji_food,
            """
            🍏 🍎 🍐 🍊 🍋 🍌 🍉 🍇 🍓 🍈 🍒 🍑 🥭 🍍 🥥 🥝 🍅 🍆 🥑 🥦 🥒 🌶️ 🌽 🥕 🥔 🍠 🥐 🍞 🥖 🧀
            🥚 🍳 🥞 🥓 🍗 🍖 🌭 🍔 🍟 🍕 🥪 🌮 🌯 🥗 🍝 🍜 🍲 🍛 🍣 🍱 🍤 🍙 🍚 🍘 🍢 🍡 🍧 🍨 🍦 🥧
            🍰 🎂 🍮 🍭 🍬 🍫 🍿 🍩 🍪 🥜 🍯 🥛 🍼 ☕ 🍵 🥤 🍶 🍺 🍻 🥂 🍷 🥃 🍸 🍹 🍾 🥄 🍴 🍽️
            """,
        ),
        EmojiCategory(
            "⚽", R.string.kb_emoji_activities,
            """
            ⚽ 🏀 🏈 ⚾ 🎾 🏐 🏉 🎱 🏓 🏸 🥅 🏒 🏑 🏏 ⛳ 🏹 🎣 🥊 🥋 🎽 ⛸️ 🎿 🏂 🏋️ 🤸 🏌️ 🏇 🧘 🏄 🏊
            🚣 🧗 🚴 🚵 🏆 🥇 🥈 🥉 🏅 🎖️ 🎗️ 🎫 🎟️ 🎪 🎭 🎨 🎬 🎤 🎧 🎼 🎹 🥁 🎷 🎺 🎸 🎻 🎲 🎯 🎳 🎮
            🎰 🧩 🎉 🎊 🎈 🎁 🎀
            """,
        ),
        EmojiCategory(
            "🚗", R.string.kb_emoji_travel,
            """
            🚗 🚕 🚙 🚌 🚎 🏎️ 🚓 🚑 🚒 🚐 🚚 🚛 🚜 🛵 🏍️ 🛺 🚲 🛴 🚨 🚃 🚄 🚅 🚆 🚇 🚉 ✈️ 🛫 🛬 🚀 🛸
            🚁 ⛵ 🚤 🛳️ ⛴️ 🚢 ⚓ ⛽ 🚧 🚦 🚥 🗺️ 🗿 🗽 🗼 🏰 🏯 🏟️ 🎡 🎢 🎠 ⛲ 🏖️ 🏝️ 🏜️ 🌋 ⛰️ 🏔️ 🗻 🏕️
            ⛺ 🏠 🏡 🏢 🏥 🏦 🏨 🏪 🏫 🏛️ ⛪ 🕌 🛕 🕍 ⛩️ 🌃 🌆 🌇 🌉 🌄 🌅
            """,
        ),
        EmojiCategory(
            "💡", R.string.kb_emoji_objects,
            """
            ⌚ 📱 💻 ⌨️ 🖥️ 🖨️ 🖱️ 💾 💿 📷 📸 📹 🎥 📞 ☎️ 📺 📻 ⏰ ⏳ 📡 🔋 🔌 💡 🔦 🕯️ 💸 💵 💰 💳 💎
            ⚖️ 🔧 🔨 🛠️ ⚙️ 🔮 🔭 🔬 💊 💉 🚽 🚿 🛁 🧹 🧺 🧻 🧼 🔑 🗝️ 🚪 🛋️ 🛏️ 🧸 🖼️ 🛍️ 🛒 🎒 👓 🕶️ 👔
            👕 👖 👗 👘 👚 👛 👜 👞 👟 👠 👡 👢 👑 👒 🎩 🎓 💄 💍 🌂 ☂️ ✉️ 📩 📦 📜 📄 📊 📈 📉 📅 📌
            📎 ✂️ 📝 ✏️ 🖊️ 🔍 🔒 🔓 📚 📖 🔔 📢
            """,
        ),
        EmojiCategory(
            "❤️", R.string.kb_emoji_symbols,
            """
            ❤️ 🧡 💛 💚 💙 💜 🖤 🤍 🤎 💔 ❣️ 💕 💞 💓 💗 💖 💘 💝 💟 💯 💢 💥 💫 💦 💨 💤 💬 💭 ✅ ❌
            ❎ ⭕ ❗ ❓ ‼️ ⁉️ ⚠️ 🚫 ⛔ 🔞 ♻️ ✔️ ✖️ ➕ ➖ ➗ ♾️ 💲 ©️ ®️ ™️ 🔴 🟠 🟡 🟢 🔵 🟣 ⚫ ⚪ 🔺
            🔻 🔶 🔷 ▶️ ⏸️ ⏹️ ⏺️ ⏭️ ⏮️ 🔀 🔁 🔂 ⬆️ ⬇️ ⬅️ ➡️ ↗️ ↘️ ↙️ ↖️ ↩️ ↪️ 🔄 🎵 🎶 ☮️ ✝️ ☪️ 🕉️ ☸️
            ✡️ ☯️ 🆗 🆕 🆒 🆓 🆘
            """,
        ),
        EmojiCategory(
            "🏁", R.string.kb_emoji_flags,
            """
            🇱🇰 🇮🇳 🇺🇸 🇬🇧 🇦🇺 🇨🇦 🇯🇵 🇰🇷 🇨🇳 🇸🇬 🇲🇾 🇹🇭 🇦🇪 🇸🇦 🇶🇦 🇰🇼 🇴🇲 🇮🇹 🇫🇷 🇩🇪 🇪🇸 🇳🇱 🇨🇭 🇸🇪 🇳🇴 🇷🇺 🇧🇷 🇿🇦 🇳🇿 🇵🇰
            🇧🇩 🇳🇵 🇲🇻 🏁 🚩 🏳️ 🏴 🏳️‍🌈
            """,
        ),
    )
}
