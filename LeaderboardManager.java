# ==========================================
#         CapturePlugin - Конфигурация
# ==========================================

# Глобальный спавн (куда телепортируют после игры)
global-spawn:
  world: world
  x: 0.5
  y: 64.0
  z: 0.5
  yaw: 0.0
  pitch: 0.0

# Глобальные настройки по умолчанию
defaults:
  hits-to-capture: 10          # Ударов для захвата точки
  points-per-second: 1         # Очков в секунду с точки
  points-to-win: 100           # Очков для победы
  countdown-seconds: 10        # Секунд обратного отсчета перед игрой
  waiting-players: 2           # Минимум игроков для начала отсчёта

# Настройки системного сообщения
system-message:
  prefix: "[Системник]"
  prefix-color: "&e"           # Цвет префикса (& коды)

# Команда выдачи кита. {player} = имя игрока, {kit} = название кита
# PlayerKits 2: "kits give {player} {kit}"
# Другие плагины: замените на нужную команду
kit-give-command: "kits give {player} {kit}"

# Списки доступных китов для кастомлобби (названия из PlayerKits 2)
custom-lobby-kits: []

# Списки доступных карт для кастомлобби (названия карт)
custom-lobby-maps: []

# Настройки визуальной части
visuals:
  platform-color-empty: RED           # Цвет стекла пустого лобби (RED/YELLOW/GREEN/LIME/BLUE и т.д.)
  platform-color-countdown: GREEN     # Цвет стекла при отсчёте
  platform-color-configuring: YELLOW  # Цвет стекла при настройке кастомлобби
  particles-default-color: WHITE      # Цвет частиц по умолчанию вокруг точек
