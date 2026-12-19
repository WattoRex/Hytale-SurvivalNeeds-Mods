package dev.survivalneeds.core;

/** Config.json (les noms de champs = les clés JSON). */
public class NeedsConfig {
    public static class NeedSettings {
        public boolean Enabled = true;
        /** Points perdus par minute (sur un max de 100). */
        public float DecayPerMinute;
        public NeedSettings() {}
        public NeedSettings(float decay) { this.DecayPerMinute = decay; }
    }
    public static class DamageSettings {
        public boolean Enabled = true;
        public float AmountPerTick = 1.0f;
        public float IntervalSeconds = 3.0f;
        /** false = les dégâts s'arrêtent avant de tuer le joueur. */
        public boolean CanKill = false;
    }
    public static class DetectionSettings {
        public int PollIntervalMs = 250;
        /** Écrit dans les logs l'ID de chaque item consommé mais non enregistré : pratique pour trouver les IDs. */
        public boolean LogUnknownConsumed = true;
    }
    public static class HudSettings {
        public boolean Enabled = true;
        /** Masque les barres quand une fenêtre/menu est ouvert (si le moteur permet de le détecter). */
        public boolean HideWhenMenuOpen = true;
    }

    public NeedSettings Hunger = new NeedSettings(2.5f);
    public NeedSettings Thirst = new NeedSettings(3.5f);
    public DamageSettings Damage = new DamageSettings();
    public DetectionSettings Detection = new DetectionSettings();
    public HudSettings Hud = new HudSettings();
}
