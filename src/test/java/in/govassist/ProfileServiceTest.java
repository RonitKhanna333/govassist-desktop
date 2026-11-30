package in.govassist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import in.govassist.dao.ConnectionFactory;
import in.govassist.dao.Db;
import in.govassist.dao.JdbcProfileDao;
import in.govassist.dao.JdbcUserDao;
import in.govassist.dao.JsonSchemeDao;
import in.govassist.model.AttributeSpec;
import in.govassist.model.Profile;
import in.govassist.service.EligibilityService;
import in.govassist.service.ProfileService;
import java.sql.DriverManager;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** JDBC exercised against H2 in PostgreSQL mode; the app itself runs on Supabase Postgres. */
class ProfileServiceTest {
    private ProfileService service;
    private ProfileService otherUser;
    private EligibilityService eligibility;
    private JdbcProfileDao dao;

    @BeforeEach void setUp() {
        String url = "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        ConnectionFactory cf = () -> DriverManager.getConnection(url);
        Db.initSchema(cf);
        Db.initSchema(cf);   // idempotent: every statement is IF NOT EXISTS
        dao = new JdbcProfileDao(cf);
        JsonSchemeDao schemes = new JsonSchemeDao();
        JdbcUserDao users = new JdbcUserDao(cf);
        long asha = users.create("Asha", "asha@example.com", "x").orElseThrow().id();
        long ravi = users.create("Ravi", "ravi@example.com", "x").orElseThrow().id();
        service = new ProfileService(dao, schemes, asha);
        otherUser = new ProfileService(dao, schemes, ravi);
        eligibility = new EligibilityService(schemes);
    }

    @Test void answersRoundTripWithTheirTypes() {
        Profile p = service.create("  Asha  ");
        assertEquals("Asha", p.name());
        Map<String, Object> answers = new LinkedHashMap<>();
        answers.put("age", 35.0);
        answers.put("owns_cultivable_land", true);
        answers.put("applicant_type", "individual");
        service.saveAnswers(p.id(), answers);
        assertEquals(answers, service.answers(p.id()));
    }

    @Test void savingReplacesTheOldAnswers() {
        Profile p = service.create("Asha");
        service.saveAnswers(p.id(), Map.of("age", 35.0, "owns_cultivable_land", true));
        service.saveAnswers(p.id(), Map.of("age", 36.0));
        assertEquals(Map.of("age", 36.0), service.answers(p.id()));
    }

    @Test void rejectsAnswersThatAreOutOfRangeOrTheWrongShape() {
        Profile p = service.create("Asha");
        for (Map<String, Object> bad : List.<Map<String, Object>>of(
                Map.of("age", -1.0), Map.of("age", 30.5), Map.of("age", "thirty"),
                Map.of("owns_cultivable_land", 1.0), Map.of("own_contribution_percent", 101.0),
                Map.of("applicant_type", "company"), Map.of("not_a_question", true))) {
            assertThrows(IllegalArgumentException.class, () -> service.saveAnswers(p.id(), bad), bad.toString());
        }
        assertTrue(service.answers(p.id()).isEmpty());
    }

    @Test void aFailedSaveKeepsTheOldAnswers() {
        Profile p = service.create("Asha");
        service.saveAnswers(p.id(), Map.of("age", 35.0));
        Map<String, Object> bad = new LinkedHashMap<>();
        bad.put("age", 40.0);
        bad.put("owns_cultivable_land", new Object());   // fails inside the DAO, mid-transaction
        assertThrows(IllegalArgumentException.class, () -> dao.replaceAnswers(p.id(), bad));
        assertEquals(Map.of("age", 35.0), service.answers(p.id()));
    }

    @Test void familyIsOneLevelDeepAndDeletingTheHeadRemovesEveryone() {
        Profile head = service.create("Ramesh");
        Profile wife = service.addFamilyMember(head.id(), "Sita", "spouse");
        service.saveAnswers(wife.id(), Map.of("is_woman", true));
        assertEquals(List.of(head.id(), wife.id()), service.list().stream().map(Profile::id).toList());
        assertThrows(IllegalArgumentException.class, () -> service.addFamilyMember(wife.id(), "Gita", "child"));
        assertThrows(IllegalArgumentException.class, () -> service.addFamilyMember(head.id(), "Gita", "cousin"));
        assertThrows(IllegalArgumentException.class, () -> service.addFamilyMember(999, "Gita", "child"));
        assertThrows(IllegalArgumentException.class, () -> service.create("   "));
        assertThrows(IllegalArgumentException.class, () -> service.create("x".repeat(101)));

        service.delete(head.id());
        assertTrue(service.list().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> service.answers(wife.id()));   // cascaded away
    }

    @Test void oneAccountCannotSeeOrTouchAnotherAccountsPeople() {
        Profile mine = service.create("Ramesh");
        service.saveAnswers(mine.id(), Map.of("age", 40.0));
        assertTrue(otherUser.list().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> otherUser.answers(mine.id()));
        assertThrows(IllegalArgumentException.class, () -> otherUser.saveAnswers(mine.id(), Map.of("age", 20.0)));
        assertThrows(IllegalArgumentException.class, () -> otherUser.addFamilyMember(mine.id(), "Gita", "child"));
        otherUser.delete(mine.id());
        assertEquals(List.of(mine), service.list());
        assertEquals(Map.of("age", 40.0), service.answers(mine.id()));
    }

    @Test void aSavedProfileGetsTheSameVerdictsAsTheEngine() {
        Profile p = service.create("Ramesh");
        Map<String, Object> answers = new LinkedHashMap<>();
        for (AttributeSpec q : eligibility.questions()) {
            if (q.kind() == AttributeSpec.Kind.BOOLEAN) answers.put(q.name(), false);
        }
        answers.put("owns_cultivable_land", true);
        service.saveAnswers(p.id(), answers);
        var kisan = eligibility.checkAll(service.answers(p.id())).stream()
                .filter(r -> r.scheme().slug().equals("pm-kisan")).findFirst().orElseThrow();
        assertEquals("ELIGIBLE", kisan.verdict().name());
        assertEquals(7, kisan.citations().size());
    }
}
