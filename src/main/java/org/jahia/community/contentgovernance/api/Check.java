package org.jahia.community.contentgovernance.api;

import java.util.Map;
import java.util.Objects;

/** An enabled check of a group, which rates an issue when it is read. */
public sealed interface Check {

    /**
     * The severity of an issue with {@code data}, null when the issue is hidden.
     */
    Severity rate(Map<String, String> data);

    record Fixed(Severity severity) implements Check {

        public Fixed {
            Objects.requireNonNull(severity);
        }

        @Override
        public Severity rate(Map<String, String> data) {
            return severity;
        }
    }

    record Graded(Direction direction, Long minor, Long major) implements Check {

        public Graded {
            Objects.requireNonNull(direction);
            if (minor == null && major == null) {
                throw new IllegalArgumentException("A graded check needs a threshold");
            }
        }

        @Override
        public Severity rate(Map<String, String> data) {
            Long value = measure(data);
            if (value == null) {
                return null;
            }
            if (major != null && direction.isPast(value, major)) {
                return Severity.MAJOR;
            }
            if (minor != null && direction.isPast(value, minor)) {
                return Severity.MINOR;
            }
            return null;
        }

        public long threshold() {
            if (minor == null || major == null) {
                return minor == null ? major : minor;
            }
            return direction.isPast(minor, major) ? major : minor;
        }

        /** The measure under {@link CheckGroup#VALUE}, null when it is absent or not an integer. */
        public static Long measure(Map<String, String> data) {
            String value = data.get(CheckGroup.VALUE);
            if (value == null) {
                return null;
            }
            try {
                return Long.parseLong(value);
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }
}
