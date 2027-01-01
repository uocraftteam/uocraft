package com.github.uocraftteam.uocraft.computer.kernel;

public interface Input {
    /** Returned, compared by identity, when there is nothing more to read. */
    @SuppressWarnings("StringOperationCanBeSimplified")
    String END = new String("<end>");
    /** Returned, compared by identity, when there is nothing to read yet. */
    @SuppressWarnings("StringOperationCanBeSimplified")
    String WAIT = new String("<wait>");

    /** @return a line without its line break, or {@link #END} or {@link #WAIT} */
    String readLine();

    /** The same, without showing it on the terminal: whoever reads it will. */
    default String readSilently() {
        return readLine();
    }

    static Input of(String content) {
        return new Input() {
            private int position;

            @Override
            public String readLine() {
                if (position >= content.length()) {
                    return END;
                }
                int end = content.indexOf('\n', position);
                String line = content.substring(position, end < 0 ? content.length() : end);
                position = end < 0 ? content.length() : end + 1;
                return line;
            }
        };
    }
}
