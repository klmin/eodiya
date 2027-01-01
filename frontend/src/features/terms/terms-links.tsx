import { Link } from "react-router";

import { TERMS, TERMS_NAMES } from "./documents";

export function TermsLinks({ base = "/terms" }: { base?: string }) {
  return (
    <nav
      aria-label="약관"
      className="flex flex-wrap justify-center gap-x-4 gap-y-1 text-xs text-muted-foreground"
    >
      {TERMS_NAMES.map((name) => (
        <Link key={name} className="underline" to={`${base}/${name}`}>
          {TERMS[name].title}
        </Link>
      ))}
    </nav>
  );
}
