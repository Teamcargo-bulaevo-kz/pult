package kz.teamcargo.pult;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.util.HashMap;
import java.util.Map;

/**
 * Frend Connect — тихие команды пульта от голосового ассистента Frend: кнопки, громкость, каналы.
 * Код кнопки берётся из настройки пульта (Config), передаётся через ИК-порт (Ir). Ответ для ассистента — в resultData.
 */
public class FrendConnectReceiver extends BroadcastReceiver {

    private static Ir ir;

    /** Как кнопку называют словами → её id в Keys. */
    private static final Map<String, String> WORDS = new HashMap<>();

    static {
        String[][] pairs = {
                {"питание", "power"}, {"вкл", "power"}, {"выкл", "power"}, {"включи", "power"}, {"выключи", "power"},
                {"громче", "volup"}, {"громкость плюс", "volup"}, {"тише", "voldown"}, {"громкость минус", "voldown"},
                {"без звука", "mute"}, {"звук", "mute"}, {"канал плюс", "chup"}, {"следующий канал", "chup"}, {"канал минус", "chdown"},
                {"предыдущий канал", "chdown"}, {"ок", "ok"}, {"ok", "ok"}, {"выбор", "ok"}, {"меню", "menu"}, {"выход", "exit"},
                {"назад", "back"}, {"инфо", "info"}, {"информация", "info"}, {"телегид", "epg"}, {"программа передач", "epg"},
                {"избранное", "fav"}, {"тв радио", "tvradio"}, {"радио", "tvradio"}, {"прошлый канал", "recall"}, {"аудио", "audio"},
                {"субтитры", "sub"}, {"телетекст", "ttx"}, {"красная", "red"}, {"зеленая", "green"}, {"зелёная", "green"},
                {"желтая", "yellow"}, {"жёлтая", "yellow"}, {"синяя", "blue"}, {"пуск", "play"}, {"играть", "play"},
                {"пауза", "pause"}, {"стоп", "stop"}, {"запись", "rec"}, {"перемотка назад", "rew"}, {"перемотка вперед", "fwd"},
                {"вверх", "up"}, {"вниз", "down"}, {"влево", "left"}, {"вправо", "right"}, {"сон", "sleep"}
        };
        for (String[] p : pairs) WORDS.put(p[0], p[1]);
        for (int i = 0; i <= 9; i++) WORDS.put(String.valueOf(i), "d" + i);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        String command = intent.getStringExtra("command");
        if (command == null) {
            setResultData("Нет команды");
            return;
        }
        final Context app = context.getApplicationContext();
        synchronized (FrendConnectReceiver.class) {
            if (ir == null) ir = new Ir(app);
        }
        if (!ir.available()) {
            setResultData("На этом телефоне нет ИК-передатчика");
            return;
        }
        final Config cfg = new Config(app);
        switch (command) {
            case "power": setResultData(press(cfg, "power", "Нажал «питание»")); return;
            case "volume_up": setResultData(press(cfg, "volup", "Громче")); return;
            case "volume_down": setResultData(press(cfg, "voldown", "Тише")); return;
            case "mute": setResultData(press(cfg, "mute", "Без звука")); return;
            case "channel_up": setResultData(press(cfg, "chup", "Следующий канал")); return;
            case "channel_down": setResultData(press(cfg, "chdown", "Предыдущий канал")); return;
            case "key": {
                String id = keyId(intent.getStringExtra("key"));
                setResultData(id == null ? "Не знаю такую кнопку пульта" : press(cfg, id, "Нажал «" + Keys.label(id) + "»"));
                return;
            }
            case "channel": {
                final String number = digits(intent.getStringExtra("number"));
                if (number.isEmpty()) {
                    setResultData("Скажи номер канала");
                    return;
                }
                for (int i = 0; i < number.length(); i++) {
                    if (cfg.command("d" + number.charAt(i)) < 0) {
                        setResultData("Цифра " + number.charAt(i) + " на пульте не настроена — открой Пульт → Настройка");
                        return;
                    }
                }
                // Цифры по очереди с паузой, как пальцем по кнопкам
                final PendingResult pending = goAsync();
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            for (int i = 0; i < number.length(); i++) {
                                ir.send(cfg.protocol(), cfg.address(), cfg.command("d" + number.charAt(i)));
                                Thread.sleep(450);
                            }
                            pending.setResultData("Включаю канал " + number);
                        } catch (InterruptedException e) {
                            pending.setResultData("Не успел набрать канал");
                        } finally {
                            pending.finish();
                        }
                    }
                }).start();
                return;
            }
            default:
                setResultData("Пульт не знает команду «" + command + "»");
        }
    }

    private static String press(Config cfg, String id, String done) {
        int code = cfg.command(id);
        if (code < 0) return "Кнопка «" + Keys.label(id) + "» не настроена — открой Пульт → Настройка";
        ir.send(cfg.protocol(), cfg.address(), code);
        return done;
    }

    /** «громче», «канал плюс», «volup», «5» → id кнопки. */
    static String keyId(String raw) {
        if (raw == null) return null;
        String k = raw.trim().toLowerCase().replace('ё', 'е');
        if (Keys.ALL.containsKey(k)) return k;
        if (WORDS.containsKey(k)) return WORDS.get(k);
        for (Map.Entry<String, String> e : WORDS.entrySet()) if (k.contains(e.getKey()) && e.getKey().length() > 2) return e.getValue();
        return null;
    }

    private static String digits(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (char ch : s.toCharArray()) if (Character.isDigit(ch)) b.append(ch);
        return b.length() > 4 ? b.substring(0, 4) : b.toString();
    }
}
