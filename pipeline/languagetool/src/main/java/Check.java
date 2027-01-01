import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;
import org.languagetool.*;

/** Reads one sentence per line. Answers each with one line: category, rule and the words in question of every match, separated by tabs. */
public class Check {
    public static void main(String[] args) throws IOException {
        var tool = new JLanguageTool(Languages.getLanguageForShortCode("de-AT"));
        var in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        var out = new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);
        for (String s; (s = in.readLine()) != null; ) {
            String text = s;
            out.println(tool.check(text).stream().map(m -> m.getRule().getCategory().getId() + "|" + m.getRule().getId() + "|" + text.substring(m.getFromPos(), m.getToPos()))
                .collect(Collectors.joining("\t")));
        }
    }
}
