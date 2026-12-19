package dev.survivalneeds.api;

/** Ce qu'un item restaure (valeurs absolues, ex. 25 = 25 points sur 100). */
public record Nutrition(float hunger, float thirst) {
    public static final Nutrition NONE = new Nutrition(0f, 0f);
    public boolean isEmpty() { return hunger == 0f && thirst == 0f; }
}
