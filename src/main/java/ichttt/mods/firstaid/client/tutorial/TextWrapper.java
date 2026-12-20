package ichttt.mods.firstaid.client.tutorial;

import java.util.ArrayList;
import java.util.List;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class TextWrapper {

    private static final int MAX_CHARS = 35;
    private static final int MINIMUM_CHARS = 29;

    private int currentLine = 0;
    private final List<String> lines = new ArrayList<String>();

    public TextWrapper(String text) {
        if (text == null) {
            return;
        }
        char[] chars = text.toCharArray();
        StringBuilder builder = new StringBuilder();
        int count = 0;
        for (char c : chars) {
            if (count < MINIMUM_CHARS) {
                builder.append(c);
            } else if (c == ' ') {
                lines.add(builder.toString());
                builder = new StringBuilder();
                count = 0;
            } else if (count >= MAX_CHARS) {
                builder.append('-');
                lines.add(builder.toString());
                builder = new StringBuilder();
                builder.append(c);
                count = 0;
            } else {
                builder.append(c);
            }
            count++;
        }
        String last = builder.toString();
        if (!last.isEmpty()) {
            lines.add(last);
        }
    }

    public int getRemainingLines() {
        return lines.size() - currentLine;
    }

    public String nextLine() {
        String s = lines.get(currentLine);
        currentLine++;
        return s;
    }
}
