package in.govassist.model;

/**
 * One question put to a person. BOOLEAN: yes/no. NUMBER: a whole or decimal
 * number inside [min, max]. CHOICE: yes stores {@code affirmativeIs}, no
 * stores {@link #OTHER}. askHi is the Hindi wording, or null.
 */
public record AttributeSpec(String name, String label, String ask, String help, String unit,
                            Kind kind, Double min, Double max, boolean integer, String affirmativeIs, String askHi) {
    public enum Kind { BOOLEAN, NUMBER, CHOICE }

    public static final String OTHER = "__other__";
}
