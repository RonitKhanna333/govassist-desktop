package in.govassist.controller;

import in.govassist.service.EligibilityService;
import in.govassist.view.SchemesView;

public final class SchemesController {
    public SchemesController(SchemesView view, EligibilityService eligibility) {
        view.list().getItems().setAll(eligibility.schemes());
        view.list().getSelectionModel().selectedItemProperty().addListener((o, a, scheme) -> view.show(scheme));
        view.list().getSelectionModel().selectFirst();
    }
}
