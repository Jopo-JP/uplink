import "i18next";
import type { defaultNS, resources } from "./index";

// Type-checks translation keys against the English source.
declare module "i18next" {
  interface CustomTypeOptions {
    defaultNS: typeof defaultNS;
    resources: (typeof resources)["en"];
  }
}
