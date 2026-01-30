package searchengine.services.Lemma;

import org.apache.lucene.morphology.LuceneMorphology;
import org.apache.lucene.morphology.english.EnglishLuceneMorphology;
import org.apache.lucene.morphology.russian.RussianLuceneMorphology;
import org.jsoup.Jsoup;
import org.springframework.stereotype.Service;
import searchengine.model.SiteModel;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class LemmaServiceImpl implements LemmaService{
    private static final Pattern RUSSIAN_WORD_PATTERN = Pattern.compile("[а-яА-ЯёЁ]+");
    private static final Pattern ENGLISH_WORD_PATTERN = Pattern.compile("[a-zA-Z]+");
    private static final String[] EXCLUDED_PARTS_OF_SPEECH = {"МЕЖД", "ПРЕДЛ", "СОЮЗ", "ЧАСТ", "МС", "INT", "PREP", "CONJ", "PART", "ARTICLE"};

    private LuceneMorphology russianMorphology;
    private LuceneMorphology englishMorphology;

    public LemmaServiceImpl(){
        try {
            russianMorphology = new RussianLuceneMorphology();
            englishMorphology = new EnglishLuceneMorphology();
        } catch (IOException ex){
            throw new RuntimeException("Не удалось инициализировать морфологические анализаторы", ex);
        }
    }



    @Override
    public Set<String> collectLemmas(String text, Set<String> lemmas, SiteModel siteModel) {

        if(text == null || text.isEmpty()){
            return lemmas;
        }

        String[] words = text.toLowerCase()
                .replaceAll("[^a-zA-Zа-яА-ЯёЁ\\s]", " ")
                .split("\\s+");

        for (String word : words) {
            if(word.isEmpty() || word.length() < 2){
                continue;
            }

            boolean isRussian = RUSSIAN_WORD_PATTERN.matcher(word).matches();
            boolean isEnglish = ENGLISH_WORD_PATTERN.matcher(word).matches();

            if(!isRussian && !isEnglish){
                continue;
            }

            try {
                LuceneMorphology morphology = isRussian ? russianMorphology : englishMorphology;
                List<String> wordInfo = morphology.getMorphInfo(word);
                if(isServiceWord(wordInfo)){
                    continue;
                }

                List<String> normalForms = morphology.getNormalForms(word);
                if(normalForms.isEmpty()){
                    continue;
                }
                String lemma = normalForms.get(0);
                lemmas.add(lemma);

            } catch (Exception ex){
                System.out.println("Не удалось обработать слово : " + word);
            }
        }
        return lemmas;
    }

    @Override
    public String clearHtml(String html) {
        if (html == null || html.isEmpty()) {
            return "";
        }
        return Jsoup.parse(html).text();
    }

    private boolean isServiceWord(List<String> wordInfo){
        for (String info : wordInfo) {
            for (String excludedPos : EXCLUDED_PARTS_OF_SPEECH) {
                if (info.toUpperCase().contains(excludedPos)) {
                    return true;
                }
            }
        }
        return false;
    }
}
