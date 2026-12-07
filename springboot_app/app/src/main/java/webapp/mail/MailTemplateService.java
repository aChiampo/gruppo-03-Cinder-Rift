package webapp.mail;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

/** Renders mail with independent HTML and TEXT resolvers, outside the MVC template engine. */
@Service
class MailTemplateService {
    private static final Set<String> TEMPLATES = Set.of("conferma-registrazione", "recupero-password",
            "conferma-cambio-password");
    private final TemplateEngine html = engine(TemplateMode.HTML, ".html");
    private final TemplateEngine text = engine(TemplateMode.TEXT, ".txt");

    Bodies render(String template, Map<String, Object> variables) {
        if (!TEMPLATES.contains(template)) {
            throw new IllegalArgumentException("Unknown mail template");
        }
        Context context = new Context(Locale.ITALIAN, variables);
        return new Bodies(text.process(template, context), html.process(template, context));
    }

    private static TemplateEngine engine(TemplateMode mode, String suffix) {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/mail/");
        resolver.setSuffix(suffix);
        resolver.setCharacterEncoding("UTF-8");
        resolver.setTemplateMode(mode);
        TemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        return engine;
    }

    record Bodies(String text, String html) {
        @Override
        public String toString() {
            return "Mail bodies";
        }
    }
}
