package de.stellantisapp;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import org.junit.Test;
import static org.junit.Assert.*;

public class HelpContentTest {
    @Test public void bothLanguagesHaveAllChaptersAndOnlyPackagedImages()throws Exception{
        Path assets=Path.of("src/main/assets/help");
        for(String language:new String[]{"de","en"}){
            String text=Files.readString(assets.resolve(language+".md"),StandardCharsets.UTF_8);
            List<HelpContent.Topic> topics=HelpContent.parse(text);
            assertEquals(10,topics.size());int pictures=0;
            for(int index=0;index<topics.size();index++){
                HelpContent.Topic topic=topics.get(index);assertTrue(topic.title.startsWith((index+1)+". "));assertFalse(topic.body.isBlank());
                for(String block:topic.blocks()){
                    Matcher image=HelpContent.IMAGE.matcher(block);
                    if(block.startsWith("!")){assertTrue(image.matches());assertTrue(Files.isRegularFile(assets.resolve(image.group(2))));pictures++;}
                }
            }
            assertEquals(11,pictures);assertTrue(topics.get(8).body.contains("NOK:MAXNBTOOLS"));
            assertFalse(text.contains("Home Assistant"));assertFalse(topics.get(8).title.contains("NOK:MAXNBTOOLS"));
            assertFalse(text.contains("092382"));assertFalse(text.contains("Wann diese Anleitung passt"));
        }
    }
    @Test public void headingsListsAndWindowsLineEndingsDoNotSplitChapters(){
        List<HelpContent.Topic> topics=HelpContent.parse("# Help\r\n\r\n## 1. Sign-in\r\n\r\n### 1. Step\r\n\r\n1. A\r\n2. B\r\n\r\n## 2. Reset\r\n\r\nEnd");
        assertEquals(2,topics.size());assertEquals("2. Reset",topics.get(1).title);assertTrue(topics.get(0).body.contains("2. B"));
        assertEquals("End",topics.get(1).body);assertTrue(HelpContent.parse("# No chapters").isEmpty());
    }
}
