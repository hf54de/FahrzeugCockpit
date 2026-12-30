package de.stellantisapp;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local help chapters shared with the editable Word export. */
final class HelpContent {
    static final Pattern IMAGE=Pattern.compile("!\\[([^\\]]+)\\]\\((images/[a-z0-9-]+\\.png)\\)");
    private static final Pattern CHAPTER=Pattern.compile("(?m)^## ([0-9]+)\\. (.+)$");

    static final class Topic {
        final String title,body;
        Topic(String title,String body){this.title=title;this.body=body;}
        String[] blocks(){return body.split("\\n\\s*\\n");}
    }

    static List<Topic> parse(String markdown){
        List<Topic> topics=new ArrayList<>();String source=markdown.replace("\r\n","\n");
        Matcher chapter=CHAPTER.matcher(source);String title=null;int start=0;
        while(chapter.find()){
            if(title!=null)topics.add(new Topic(title,source.substring(start,chapter.start()).trim()));
            title=chapter.group(1)+". "+chapter.group(2).trim();start=chapter.end();
        }
        if(title!=null)topics.add(new Topic(title,source.substring(start).trim()));
        return topics;
    }
}
