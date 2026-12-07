"""OEM drawable -> icon-pack picture, per theme.

camp: Sweet Pixel Cozy Bakery (assets/icons/cozy*, 96 px); the title heart is the launcher's
      Lucid heart (assets/icons/lucid, CC0, bark ink), drawn at 1 px per pixel-art cell.
girly: Retro Girly, the pack's own small PNGs (PNG/<size>/NNN-name.png in either pack folder).
Paths are relative to the repo root (camp) or the Retro pack folders (girly).
The battery/SIM/sound/airplane glyphs stay as the OEM vectors, recoloured (no pack has them).
"""
# name: (size key from themes.LAYOUT, camp source, girly retro file stem)
ICONS = {
    # mode rows (incoming call, missed call, SMS, music, radio, alarm, timer, steps, KakaoTalk)
    "ic_call":         ("mode_icon",   "assets/icons/cozy/phone.png",     "070-phone-handset"),
    "ic_miss_call":    ("mode_icon",   "assets/icons/cozy-all/phone-1.png", "108-telephone"),
    "ic_message":      ("mode_icon",   "assets/icons/cozy/messages.png",  "106-chat-heart"),
    "ic_safe_message": ("mode_icon",   "assets/icons/cozy/safety.png",    "121-security-shield"),
    "ic_kakaotalk":    ("mode_icon",   "assets/icons/cozy-all/wechat.png", "107-chat-conversation"),
    "ic_music":        ("mode_icon",   "assets/icons/cozy/music.png",     "011-music-cd"),
    "ic_radio":        ("mode_icon",   "assets/icons/cozy/radio.png",     "146-cassette-player"),
    "ic_clock":        ("mode_icon",   "assets/icons/cozy/clock.png",     "030-alarm-clock"),
    "ic_timer":        ("mode_icon",   "assets/icons/cozy-all/clock-1.png", "057-hourglass"),
    "ic_step":         ("mode_icon",   "assets/icons/cozy/pedometer.png", "101-stopwatch"),
    # bottom strip
    "ic_missed_call":  ("status_icon", "assets/icons/cozy-all/phone-1.png", "108-telephone"),
    "ic_unread_msg":   ("status_icon", "assets/icons/cozy-all/mail.png",  "007-mail"),
    # title bar
    "k95_heart":       ("heart_px",    "assets/icons/lucid/lucid-heart.svg",     "150-heart-shortcut"),
}
