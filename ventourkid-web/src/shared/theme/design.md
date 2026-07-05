# VentourKids Landing Page Design System

This document captures the current VentourKids landing page style so future marketing pages can reuse the same visual language, spacing, components, motion, and content structure.

Primary implementation files:

```text
src/features/marketing
|-- components
|   |-- BrandLogo.tsx
|   |-- BromoHero.tsx
|   |-- MarketingPillButton.tsx
|   `-- SectionLabel.tsx
|-- data
|   `-- landingData.ts
|-- pages
|   `-- LandingPage.tsx
|-- sections
|   |-- BookingSection.tsx
|   |-- FooterSection.tsx
|   |-- MomentsSection.tsx
|   |-- PackagesSection.tsx
|   `-- TestimonialsSection.tsx
`-- design.md
```

## Brand

### Name

- Product/brand name: `VentourKids`
- Current landing route: `/`
- Brand personality: premium adventure travel, warm, calm, scenic, guided, trustworthy.
- Page goal: turn visitors into tour-booking leads while making the trip feel vivid and safe.

### Logo Treatment

Use the same logo structure everywhere:

```text
Logo
|-- circular compass icon
`-- VentourKids wordmark
```

Current implementation:

- Icon: `Compass` from `lucide-react`
- Icon container size: `size-9`
- Icon border: `border-2`
- Wordmark size: `text-[22px]`
- Wordmark weight: `font-semibold`
- Light version: white icon/text
- Dark version: `neutral-950` icon/text

### Copy Tone

- Short, cinematic, and practical.
- Use verbs like "Discover", "Experience", "Explore", "Reserve", "Book".
- Avoid corporate/productivity wording.
- Keep section paragraphs to 1-2 lines on desktop when possible.

## Page Type

Public marketing landing page for Mount Bromo tour booking.

The page is not a dashboard and should not feel like an admin tool. It uses full-bleed scenic imagery, centered editorial headings, rounded cards, soft glass surfaces, and minimal controls.

## Current Page Assembly

`LandingPage.tsx` only composes sections:

```text
LandingPage
|-- BromoHero
|-- MomentsSection
|-- PackagesSection
|-- TestimonialsSection
|-- BookingSection
`-- FooterSection
```

The landing page wrapper:

- `main`: `min-h-screen overflow-x-hidden bg-[#efefef] font-sans text-neutral-950`
- Inner surface: `bg-white`
- The page adds `landing-page-body` to `document.body` while mounted to hide visible browser scrollbars on the marketing landing page.

## UI Tree

```text
VentourKids Landing Page
|-- Hero / Top Page
|   |-- Full-bleed scenic Mount Bromo background image
|   |-- Overlay layer
|   |   |-- subtle black vertical gradient
|   |   `-- warm radial orange highlight near top-right
|   |-- Header
|   |   |-- VentourKids logo
|   |   |-- Glass pill navigation
|   |   |   |-- Home
|   |   |   |-- Packages
|   |   |   |-- Gallery
|   |   |   |-- How it works
|   |   |   `-- Contact
|   |   `-- Book now pill button
|   |-- Center badge: East Java's Natural Wonder
|   |-- Hero headline
|   |   |-- Unforgettable Mount Bromo
|   |   `-- Sunrise Experience
|   |-- People joined glass card
|   |   |-- Avatar stack
|   |   |-- 50+ mini pill
|   |   |-- People Joined label
|   |   |-- Supporting paragraph
|   |   `-- Book now pill button
|   `-- Image rail
|       |-- Active Volcano Walk card
|       |   |-- rounded image
|       |   |-- card title
|       |   `-- micro description
|       |-- Preview image 1
|       |-- Preview image 2
|       `-- Preview image 3
|-- Moments Section
|   |-- SectionLabel: Pure Adventure
|   |-- Center heading
|   |-- Supporting paragraph
|   |-- Horizontal image carousel
|   |   |-- Misty Ridge
|   |   |-- Sunrise Bench
|   |   |-- Family Vista
|   |   |-- Sea of Sand Exploration
|   |   |-- Jeep Stop
|   |   `-- Cloud Balloon
|   `-- Arrow controls and progress track
|-- Packages Section
|   |-- SectionLabel: Bromo Tours
|   |-- Center heading
|   |-- Supporting paragraph
|   |-- Large feature image card
|   `-- Package grid
|       |-- Sunrise Explorer
|       |-- Adventure Trail
|       |-- Night & Stars Escape
|       `-- Private Bromo Journey
|-- Testimonials Section
|   |-- SectionLabel: Captured Memories
|   |-- Center heading
|   |-- Supporting paragraph
|   `-- Tilted testimonial cards
|       |-- Image
|       |-- 5 star rating
|       |-- Reviewer name
|       `-- Quote
|-- Booking Section
|   |-- Oversized title: How to Book Your Tour
|   |-- Keyword row
|   |-- Left image card
|   |   |-- guide image
|   |   `-- glass CTA strip
|   `-- Right steps list
|       |-- Choose a Package
|       |-- Check Availability
|       |-- Make a Reservation
|       `-- Enjoy the Experience
`-- Footer Section
    |-- Image CTA
    |   |-- scenic image
    |   |-- dark overlay
    |   |-- headline
    |   |-- supporting paragraph
    |   `-- Reserve Your Tour Now CTA
    |-- Brand information
    |-- Quick links
    |-- Contact info
    |-- Email subscribe form
    |-- Social icon buttons
    `-- Copyright
```

## Design Tokens

### Colors

Use mostly neutral colors, white surfaces, and scenic image color as the emotional accent. Avoid adding large blocks of bright brand colors.

```text
Page background          #efefef
Main surface             #ffffff
Primary text             Tailwind neutral-950
Secondary text           Tailwind neutral-500
Muted surface            Tailwind neutral-100
Soft border              Tailwind neutral-200
Dark CTA                 Tailwind neutral-950
Dark CTA text            #ffffff
Hero text                #ffffff
Glass border             rgba(255,255,255,0.25) to rgba(255,255,255,0.50)
Glass background         rgba(255,255,255,0.13) to rgba(255,255,255,0.20)
Hero black overlay       rgba(0,0,0,0.08) to rgba(0,0,0,0.22)
Hero warm overlay        rgba(255,137,75,0.24)
Rating stars             Tailwind amber-400
```

### Color Usage Rules

- Use white for page sections and card backgrounds.
- Use `neutral-950` for headings and primary actions.
- Use `neutral-500` for body text and secondary metadata.
- Use translucent white glass only on image backgrounds.
- Do not introduce saturated purple, blue gradients, or beige-only palettes.
- Let photography provide warmth and visual variety.

### Typography

Global font:

```css
font-family: 'Plus Jakarta Sans', Inter, system-ui, -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif;
```

Type scale:

```text
Hero H1
- class: text-[clamp(42px,6.6vw,58px)] font-light leading-[1.08]
- emphasis line: font-semibold

Section H2
- class: text-[44px] to text-[48px] font-medium leading-tight
- use gray inline emphasis with text-neutral-500

Booking mega heading
- class: text-[86px] font-medium leading-none tracking-tight

Card title
- class: text-lg font-semibold or text-[15px] font-medium

Body
- class: text-sm to text-base text-neutral-500 leading-6/leading-7

Micro copy
- class: text-[10px] to text-xs leading-4/leading-5

Button text
- class: text-sm font-medium
```

Typography rules:

- Do not use negative letter spacing except `tracking-tight` on the booking mega heading.
- Do not scale text with viewport width except the hero clamp.
- Use large type only for true section headings and hero content.
- Keep card text compact.

### Radius

```text
Pills and circular controls      rounded-full
Hero bottom edge                 rounded-b-[24px]
Hero glass card                  rounded-[18px]
Hero rail images                 rounded-[28px]
Section label pill               rounded-full
Moment cards                     rounded-[18px]
Package feature card             rounded-[22px]
Package images                   rounded-[16px]
Testimonial cards                rounded-[13px]
Booking image card               rounded-[24px]
Booking glass strip              rounded-t-[18px]
Footer page container bottom     rounded-b-[28px]
```

Radius rules:

- Use stronger rounding for travel imagery than for text-only cards.
- Use `rounded-full` for navigation, badges, buttons, arrows, social buttons.
- Keep nested UI clean. Do not put decorative cards inside unrelated decorative cards.

### Shadows

```text
Hero glass card
0 18px 50px rgba(0,0,0,0.18)

Testimonial cards
0 22px 42px rgba(0,0,0,0.08)

Glass pill inset highlight
inset 0 1px 0 rgba(255,255,255,0.22 to 0.30)

Default card shadow
shadow-sm
```

Shadow rules:

- Most surfaces should be flat or lightly shadowed.
- Use stronger shadows only when an element floats over a photo.
- Do not use colored glow shadows.

### Spacing

```text
Hero header top padding          28px
Hero content top offset          68px from header area
Hero card bottom                 56px
Hero left card x-position        12.15% on desktop
Hero rail x-position             45.65% on desktop
Section vertical padding         80px to 96px
Section label bottom margin      32px
Heading paragraph margin         20px
Carousel/card top margin         64px to 80px
Footer content gap               40px
```

Max widths:

```text
Hero header                      888px
Hero title group                 820px
Moments heading                  620px
Packages heading                 760px
Packages grid                    1000px
Booking section                  940px
Footer CTA image                 full viewport width
Footer link grid                 940px
```

Spacing rules:

- Sections should breathe vertically. Prefer `py-20`, `py-24`.
- Keep centered intro text narrow.
- Use wide image/card layouts after the intro copy.
- Use `gap-5`, `gap-8`, `gap-10` as default layout gaps.

## Component Specifications

### BrandLogo

File: `components/BrandLogo.tsx`

Purpose:

- Reusable logo for footer and any non-hero marketing surfaces.

Props:

```ts
{ light?: boolean }
```

Use:

- `light=true` on dark/photo backgrounds.
- Default on white backgrounds.

Visual:

- Circular compass icon: `size-9`, `border-2`
- Wordmark: `VentourKids`, `text-[22px]`, `font-semibold`

### BromoHero

File: `components/BromoHero.tsx`

Purpose:

- Full first-viewport landing hero.
- Must remain the strongest visual moment on the page.

Current hero assets:

```text
heroImage
https://images.unsplash.com/photo-1505993597083-3bd19fb75e57?auto=format&fit=crop&w=2400&q=90

activeVolcanoImage
https://images.unsplash.com/photo-1513597839793-5362a50bdb2c?auto=format&fit=crop&w=900&q=90

railImages
- https://images.unsplash.com/photo-1687226014417-b22aaaa288e7?auto=format&fit=crop&w=700&q=90
- https://images.unsplash.com/photo-1500534314209-a25ddb2bd429?auto=format&fit=crop&w=700&q=90
- https://images.unsplash.com/photo-1505993597083-3bd19fb75e57?auto=format&fit=crop&w=700&q=90
```

Hero dimensions:

```text
Section min height               760px
Desktop fixed height             761px
Header max width                 888px
Hero title max width             820px
People card width                276px desktop, 278px mobile
Active image card width          240px
Active image height              194px
Preview image size               136px x 238px
```

Hero layout:

```text
Header
- top: 28px
- centered max width 888px
- logo left, nav center, CTA right

Headline group
- margin-top: 68px
- centered
- badge above title

Left glass card
- absolute bottom: 56px
- desktop left: 12.15%
- mobile centered

Image rail
- desktop only
- absolute bottom: 56px
- left: 45.65%
- hidden below lg
```

Hero styling:

- Background image is full-bleed with `object-cover object-center`.
- Use two overlay layers:
  - vertical black gradient
  - warm radial overlay near top-right
- Keep all text white.
- Use glass surfaces for nav, badge, CTA, and left info card.

### MarketingPillButton

File: `components/MarketingPillButton.tsx`

Purpose:

- Generic rounded CTA button used outside the custom hero CTA.

Props:

```ts
{
  children: ReactNode
  dark?: boolean
}
```

Visual:

- `rounded-full`
- text size: `text-sm`
- icon circle: `size-9`
- hover: scale 1.04
- tap: scale 0.98

Usage:

- Use glass variant on photo backgrounds.
- Use `dark=true` for primary CTAs on white surfaces if needed.

### SectionLabel

File: `components/SectionLabel.tsx`

Purpose:

- Small centered section eyebrow consisting of a text pill and a circular sparkles icon.

Visual:

```text
Wrapper        mb-8 flex items-center justify-center gap-2
Text pill      rounded-full border border-neutral-200 bg-white px-5 py-3 text-sm
Icon circle    size-11 rounded-full border border-neutral-200 bg-white
Icon           Sparkles size 17
```

Use at the top of most landing sections.

## Section Specifications

### MomentsSection

File: `sections/MomentsSection.tsx`

Purpose:

- Shows emotional travel moments in a horizontally scrolling/editorial image row.

Content from `landingData.ts`:

```text
Misty Ridge
Sunrise Bench
Family Vista
Sea of Sand Exploration
Jeep Stop
Cloud Balloon
```

Layout:

- Section: `overflow-hidden py-24`
- Intro max width: `620px`
- Heading: `text-[48px] font-medium leading-tight`
- Carousel: `mt-16 flex min-w-max items-end gap-4 px-4`
- Cards:
  - normal width: `250px`
  - wide width: `290px`
  - image heights alternate `330px` and `270px`

Behavior:

- Card hover: lift `y: -8`
- Wide card includes text and arrow button.
- Bottom controls are visual only: left arrow, progress bar, right arrow.

### PackagesSection

File: `sections/PackagesSection.tsx`

Purpose:

- Presents tour packages and prices.

Package data:

```text
Sunrise Explorer        $39 / person
Adventure Trail         $69 / person
Night & Stars Escape    $109 / person
Private Bromo Journey   $149 / person
```

Layout:

- Section max width: `1000px`
- Section padding: `py-20`
- Intro max width: `760px`
- Grid: `md:grid-cols-[1.45fr_1fr_1fr]`
- Large feature card:
  - spans two rows
  - min height `760px`
  - rounded `22px`
  - gradient overlay from bottom
- Package images:
  - height `240px`
  - rounded `16px`

Behavior:

- Feature and package cards lift on hover by `8px`.
- Package CTA button scales to `1.04` on hover.

### TestimonialsSection

File: `sections/TestimonialsSection.tsx`

Purpose:

- Creates social proof through tilted memory cards.

Content names:

```text
Nia Putri
Ahmad Fauzi
Alya Rahman
Rizky Aditya
Siti Nurhaliza
```

Layout:

- Section: `overflow-hidden py-24`
- Intro max width: `620px`
- Card row: `mt-20 flex min-w-max justify-center gap-4`
- Card width: `250px`
- Image height: `260px`
- Card radius: `13px`
- Card shadow: `0 22px 42px rgba(0,0,0,0.08)`

Behavior:

- Cards begin with small rotation classes:
  - `-rotate-3`
  - `rotate-2`
  - `rotate-0`
  - `rotate-3`
  - `-rotate-2`
- On hover:
  - lift `y: -10`
  - rotate back to `0`

### BookingSection

File: `sections/BookingSection.tsx`

Purpose:

- Explains how the user books in four steps.

Steps:

```text
1. Choose a Package
2. Check Availability
3. Make a Reservation
4. Enjoy the Experience
```

Layout:

- Section max width: `940px`
- Section padding: `py-20`
- Main title:
  - `text-[86px]`
  - `font-medium`
  - `leading-none`
  - `tracking-tight`
- Keyword row: flex wrap, spread across width.
- Main content grid: `md:grid-cols-[1fr_1fr]`
- Left image height: `470px`
- Image radius: `24px`
- Glass CTA strip: absolute bottom, `left-5 right-5`, rounded top `18px`
- Steps:
  - first step has `bg-neutral-100`
  - other steps are white
  - number square: `size-11 rounded-xl bg-white`

Behavior:

- Step item hover: lift `y: -5`.

### FooterSection

File: `sections/FooterSection.tsx`

Purpose:

- Final CTA plus footer navigation/contact.

Layout:

- Footer wrapper: `mb-4 bg-white pb-16`
- CTA image:
  - forced full viewport width with `w-screen`
  - centered with `left-1/2 -translate-x-1/2`
  - min height `100vh`
  - no max-width constraint
  - no card-style radius
  - dark overlay `bg-black/40`
  - centered text content with horizontal padding
- Footer grid:
  - max width `940px`
  - margin top `mt-24`
  - horizontal padding `px-8`
  - desktop grid: `md:grid-cols-[1.35fr_.55fr_.9fr_1.35fr]`

Content:

```text
Email: hello@ventourkids.com
Phone: +62 8XX XXXX XXX
Location: East Java, Indonesia
Copyright: (c) 2026 VentourKids. All rights reserved.
```

Subscribe form:

- Container: rounded full, border `neutral-200`, padding `p-1`
- Input: transparent, no outline
- Button: dark pill, white text

Social icons:

- Icons: `Video`, `Compass`, `Camera`, `X`
- Button: `size-10 rounded-full border border-neutral-200`

## Data Model

File: `data/landingData.ts`

Use this file for repeatable landing content. Do not hardcode repeated package, testimonial, or moment data inside sections unless the section is unique.

Types:

```ts
export type PackageCard = {
  title: string
  description: string
  price: string
  image: string
}

export type MomentCard = {
  title: string
  description: string
  image: string
  wide?: boolean
}

export type TestimonialCard = {
  name: string
  quote: string
  image: string
  rotate: string
}
```

Shared motion token:

```ts
export const fadeUp = {
  initial: { opacity: 0, y: 34 },
  whileInView: { opacity: 1, y: 0 },
  viewport: { once: true, margin: '-80px' },
  transition: { duration: 0.7, ease: 'easeOut' },
}
```

## Motion Guidelines

Use Framer Motion from `motion/react`.

Required motion patterns:

```text
Section entrance
- opacity: 0 to 1
- y: 34 to 0
- duration: 0.7
- ease: easeOut
- viewport once

Card hover
- y: -5 to -10 depending on card size

Button hover
- scale: 1.04

Button tap
- scale: 0.98

Testimonial hover
- y: -10
- rotate: 0
```

Motion rules:

- Keep movement subtle.
- Do not animate layout in a way that causes text reflow.
- Use hover lift on cards and button scale on CTAs.
- Do not add bouncing, spinning, or decorative animation.

## Responsive Rules

Current responsive behavior:

- Hero image rail is hidden below `lg`.
- Hero glass card centers horizontally on smaller screens.
- Header nav is hidden below `md`; logo and CTA remain.
- Package grid stacks naturally below desktop.
- Booking section stacks below desktop.
- Footer grid stacks below desktop.

Rules for new pages:

- Always keep the first viewport useful without horizontal scrolling.
- Use `overflow-x-hidden` on marketing page wrappers.
- Long horizontal visual rows may use `min-w-max`, but the page itself must not create accidental horizontal scrollbar.
- Keep hero text readable on mobile with clamp-based font sizing.
- Avoid fixed widths without mobile fallback.

## Reusable Page Template

Use this structure for future pages with the same style:

```tsx
function NewMarketingPage() {
  return (
    <main className="min-h-screen overflow-x-hidden bg-[#efefef] font-sans text-neutral-950">
      <div className="bg-white">
        <HeroLikeSection />
        <IntroImageSection />
        <OfferGridSection />
        <SocialProofSection />
        <ProcessSection />
        <FooterSection />
      </div>
    </main>
  )
}
```

## Tailwind Recipes

### Glass Pill

```text
rounded-full border border-white/35 bg-white/18 p-1 text-sm backdrop-blur-md
shadow-[inset_0_1px_0_rgba(255,255,255,0.3)]
```

### Glass Card On Image

```text
rounded-[18px] border border-white/25 bg-white/13 text-white
shadow-[0_18px_50px_rgba(0,0,0,0.18)] backdrop-blur-md
```

### Center Section Intro

```text
mx-auto max-w-[620px] text-center
```

### Large Editorial Heading

```text
text-[44px] font-medium leading-tight text-neutral-950
```

### Muted Paragraph

```text
mt-5 text-base leading-7 text-neutral-500
```

### Rounded Image Card

```text
overflow-hidden rounded-[18px] bg-white shadow-sm
```

### Dark CTA Button

```text
rounded-full bg-neutral-950 px-6 py-3 text-sm text-white
```

## Do And Do Not

### Do

- Use scenic, inspectable travel imagery.
- Keep the brand name as `VentourKids`.
- Keep headings centered for marketing sections.
- Use `SectionLabel` for consistent section eyebrows.
- Use rounded full pills for CTAs and nav controls.
- Use `neutral-950` for primary actions.
- Use `neutral-500` for body copy.
- Keep pages airy and image-led.
- Use `landingData.ts` for repeated data.
- Use ASCII-safe text in design docs and code comments.

### Do Not

- Do not turn marketing pages into dashboard layouts.
- Do not use heavy boxed sections or cards inside cards.
- Do not add decorative gradient blobs or abstract SVG backgrounds.
- Do not introduce a new dominant color system without updating this document.
- Do not use negative letter spacing broadly.
- Do not make all sections look like the same card grid.
- Do not put instructional UI text on the page.
- Do not add a visible nested scrollbar inside landing sections.

## Checklist For New Pages

Before shipping a new page in this style:

```text
[ ] Uses VentourKids brand naming.
[ ] Uses Plus Jakarta Sans.
[ ] Uses white main surface and #efefef page background.
[ ] Has centered section intro text.
[ ] Uses SectionLabel where appropriate.
[ ] Uses rounded photographic cards.
[ ] Uses glass only over imagery.
[ ] Uses neutral text hierarchy.
[ ] Uses button hover scale and card hover lift.
[ ] Does not create accidental horizontal scroll.
[ ] Looks balanced at desktop and mobile widths.
[ ] Build passes with npm run build.
```
