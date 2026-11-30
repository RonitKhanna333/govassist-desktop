package in.govassist.service;

import in.govassist.dao.SchemeDao;
import in.govassist.engine.RuleEngine;
import in.govassist.model.AttributeSpec;
import in.govassist.model.EvalResult;
import in.govassist.model.Scheme;
import java.util.List;
import java.util.Map;

public final class EligibilityService {
    private final SchemeDao schemes;

    public EligibilityService(SchemeDao schemes) { this.schemes = schemes; }

    public List<Scheme> schemes() { return schemes.findAll(); }

    public List<AttributeSpec> questions() { return schemes.attributes(); }

    /** One verdict per scheme. An absent answer is "not asked yet", not "no". */
    public List<EvalResult> checkAll(Map<String, Object> answers) {
        return schemes.findAll().stream().map(s -> RuleEngine.decide(s, answers)).toList();
    }
}
