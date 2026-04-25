name: CapturePlugin
version: '${project.version}'
main: ru.capturegame.CapturePlugin
api-version: '1.21.4'
description: Плагин захвата точек с лобби и кастомлобби
authors: [CaptureGame]

softdepend:
  - PlayerKits
  - TAB
  - PlaceholderAPI

commands:
  game:
    description: Главная команда управления игрой
    usage: /game
    permission: capturegame.admin
  rejoin:
    description: Вернуться в игру после выхода
    usage: /rejoin
  leave:
    description: Покинуть режим наблюдателя
    usage: /leave
  points:
    description: Показать очки команд
    usage: /points
  spec:
    description: Наблюдать за активными играми
    usage: /spec
  glowtest:
    description: Диагностика свечения
    usage: /glowtest [info|apply|force]
  msg:
    description: Личное сообщение
    usage: /msg <игрок> <сообщение>
    aliases: [tell, w, whisper]
  r:
    description: Ответить на последнее сообщение
    usage: /r <сообщение>
    aliases: [reply]
  ignore:
    description: Заигнорировать игрока
    usage: /ignore <игрок>
  unignore:
    description: Снять игнор
    usage: /unignore <игрок>
  team:
    description: Чат своей команды во время игры
    usage: /team <сообщение>
  lc:
    description: Локальный чат в радиусе
    usage: /lc <сообщение>
    aliases: [tc, teamchat]
  pinfo:
    description: Профиль игрока
    usage: /pinfo [ник]
  effects:
    description: Магазин и хранилище эффектов
    usage: /effects [shop]
  svtp:
    description: Телепорт на виртуальный сервер
    usage: /svtp <название>
  kit:
    description: Управление своими китами
    usage: /kit <save|leave> [название]
  tokens:
    description: Управление токенами для запуска игр
    usage: /tokens [give|take|check|reload]
    aliases: [token]

permissions:
  capturegame.admin:
    description: Доступ к командам администратора
    default: op
  capturegame.play:
    description: Возможность играть
    default: true
  capturegame.spec:
    description: Наблюдать за играми
    default: true
  capturegame.tokens:
    description: Управление токенами других игроков
    default: op
