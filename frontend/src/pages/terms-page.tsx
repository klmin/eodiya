import { Link, useParams } from "react-router";

import { findTerms, TERMS_VERSION } from "@/features/terms/documents";
import { NotFoundPage } from "@/pages/not-found-page";

/** 로그인하지 않아도 본다. */
export function TermsPage({ back }: { back: { to: string; label: string } }) {
  const terms = findTerms(useParams().name);
  if (!terms) return <NotFoundPage />;
  return (
    <main className="mx-auto flex w-full max-w-xl flex-col gap-8 px-4 py-8">
      <header className="flex flex-col gap-1">
        <Link className="text-sm text-muted-foreground underline" to={back.to}>
          {back.label}
        </Link>
        <h1 className="text-2xl font-semibold">{terms.title}</h1>
        <p className="text-sm text-muted-foreground">{TERMS_VERSION}부터</p>
      </header>
      {terms.sections.map(({ heading, lines }) => (
        <section key={heading} className="flex flex-col gap-2">
          <h2 className="font-semibold">{heading}</h2>
          <ul className="flex list-disc flex-col gap-1 pl-5 text-sm">
            {lines.map((line) => (
              <li key={line}>{line}</li>
            ))}
          </ul>
        </section>
      ))}
    </main>
  );
}
