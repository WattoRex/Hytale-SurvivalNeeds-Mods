package dev.survivalneeds.hytale;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.Map;

/**
 * Essaie de savoir si le joueur a une fenêtre / page personnalisée ouverte (inventaire, coffre, établi...).
 * Utilise la réflexion car les noms exacts (getPageManager / getWindowManager) ne sont pas vérifiés.
 * Si rien n'est trouvé, renvoie toujours false (le HUD reste alors géré par le moteur).
 * Le menu Échap / pause est côté client : non détectable ici.
 */
final class MenuDetector {
    private MenuDetector() {}

    private static final String[][] PROBES = {
            // { méthode sur Player, méthode sur le résultat }
            {"getPageManager", "getCustomPage"},
            {"getWindowManager", "getWindows"},
    };

    static boolean isMenuOpen(Object player) {
        for (String[] p : PROBES) {
            try {
                Object mgr = call(player, p[0]);
                if (mgr == null) continue;
                Object res = call(mgr, p[1]);
                if (res == null) continue;
                if (res instanceof Collection<?> c) { if (!c.isEmpty()) return true; }
                else if (res instanceof Map<?, ?> m) { if (!m.isEmpty()) return true; }
                else if (res instanceof Object[] a) { if (a.length > 0) return true; }
                else return true; // un objet "page" non nul = une page est ouverte
            } catch (Throwable ignored) { /* méthode absente : on essaie la suivante */ }
        }
        return false;
    }

    private static Object call(Object target, String name) throws Exception {
        Method m = target.getClass().getMethod(name);
        return m.invoke(target);
    }
}
