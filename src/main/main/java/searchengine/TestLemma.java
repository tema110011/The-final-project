package searchengine;

import org.apache.lucene.morphology.LuceneMorphology;
import org.apache.lucene.morphology.russian.RussianLuceneMorphology;

import java.io.IOException;
import java.util.List;

public class TestLemma {
    public static void main(String[] args) throws IOException {
        LuceneMorphology luceneMorph = new RussianLuceneMorphology();
        List<String> wordForms = luceneMorph.getMorphInfo("эх");
        for (String wordForm : wordForms) {
            String[] lastWord = wordForm.split(" ");
            for (String s : lastWord) {
            }
        }
        wordForms.forEach(s -> System.out.println(s));
    }
}
