/*
 * Bracket Block - React sample.
 * All brace and string kinds: ( ) [ ] { } < > ' ' " " """ """ ` `
 */
import React from 'react';

type Props = { title: string; values: number[] };

export function Card({ title, values }: Props) {
  const summary = `count: ${values.length}`;
  const compared = 1 < 2 && 2 > 1;
  const single = 'single';
  const double = "double";
  const triple = '"""triple"""';
  return (
    <section className="card" data-angle="1 &lt; 2 &gt; 0">
      <h2>{title}</h2>
      <p>{summary}</p>
      <ul>{values.map((value) => <li key={value}>{value}</li>)}</ul>
      <small>{compared ? (double + single + triple) : 'out of range'}</small>
    </section>
  );
}
