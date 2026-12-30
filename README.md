# NEXUS Android App v7

- Battery charging par green, discharging par orange, low par red
- Header mein Wi-Fi + laptop IP, duplicate Live hata diya
- Hero graph par 0% / 50% / 100% Y-axis labels
- Alert History: last 24 hours, date-time, component, level
- Server pending_events / alerts aayen to app sync kar leti hai
- Chat quick commands: status cpu ram battery disk wifi internet logs top time help
- Chat autocomplete suggestions typing par
- server/ws_server.py battery is_charging flag bhejta hai
- Server: HTTP 8765, WebSocket 8766
- v8.5.2: header IP truncation fix, hero cached text ek line,
  Home par duplicate banner hata diya, cached network "Was connected",
  offline alert cooldown 1 minute
- v8.5: Alert History mein repeated events collapse. Same title +
  component + level ek group card, count badge, tap par pichle
  events ki timeline. Header groups + total alerts. History cap
  100 se 200.
- v8.5.1: group badge squeeze fix (title ellipsis, badge ek line),
  group key title+level taake Laptop offline / Back online ke
  duplicate groups merge hon.
- v8.5.2: Clear ka time alerts_cleared_at mein save. App aur
  background service dono sync mein us se purane server events
  skip karte hain, taake Clear ke baad laptop events wapas na ayen.
  Naye events normal ayenge.
