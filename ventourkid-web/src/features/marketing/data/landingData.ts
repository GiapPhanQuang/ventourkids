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

export const heroImage =
  'https://images.unsplash.com/photo-1464822759023-fed622ff2c3b?auto=format&fit=crop&w=2200&q=90'
export const volcanoImage =
  'https://images.unsplash.com/photo-1517824806704-9040b037703b?auto=format&fit=crop&w=1400&q=90'
export const mountainImage =
  'https://images.unsplash.com/photo-1464822759023-fed622ff2c3b?auto=format&fit=crop&w=1200&q=90'
export const sunriseImage =
  'https://images.unsplash.com/photo-1500534314209-a25ddb2bd429?auto=format&fit=crop&w=1200&q=90'
export const nightImage =
  'https://images.unsplash.com/photo-1519681393784-d120267933ba?auto=format&fit=crop&w=1200&q=90'
export const trailImage =
  'https://images.unsplash.com/photo-1501555088652-021faa106b9b?auto=format&fit=crop&w=1200&q=90'
export const peopleImage =
  'https://images.unsplash.com/photo-1527631746610-bca00a040d60?auto=format&fit=crop&w=1200&q=90'
export const jeepImage =
  'https://images.unsplash.com/photo-1533473359331-0135ef1b58bf?auto=format&fit=crop&w=1200&q=90'

export const packageCards: PackageCard[] = [
  {
    title: 'Sunrise Explorer',
    description: "Experience Mount Bromo's iconic sunrise with a smooth, guided tour.",
    price: '$39',
    image: sunriseImage,
  },
  {
    title: 'Adventure Trail',
    description: 'Go deeper into Bromo with crater hikes and off-road jeep exploration.',
    price: '$69',
    image: trailImage,
  },
  {
    title: 'Night & Stars Escape',
    description: 'A premium night-to-sunrise experience for stargazers and photographers.',
    price: '$109',
    image: nightImage,
  },
  {
    title: 'Private Bromo Journey',
    description: 'A fully personalized Bromo adventure with private transport and guide.',
    price: '$149',
    image: mountainImage,
  },
]

export const moments: MomentCard[] = [
  { title: 'Misty Ridge', description: 'Soft clouds rolling over volcanic ridges.', image: peopleImage },
  { title: 'Sunrise Bench', description: 'Quiet lookout above the Tengger caldera.', image: volcanoImage },
  { title: 'Family Vista', description: 'A clear morning framed by Mount Bromo.', image: mountainImage },
  {
    title: 'Sea of Sand Exploration',
    description: 'Cross the vast volcanic desert by 4x4 jeep or on foot.',
    image: jeepImage,
    wide: true,
  },
  { title: 'Jeep Stop', description: 'A classic Bromo trail pause.', image: trailImage },
  { title: 'Cloud Balloon', description: 'Golden sky over the crater basin.', image: sunriseImage },
]

export const testimonials: TestimonialCard[] = [
  {
    name: 'Nia Putri',
    quote: 'An amazing experience! Sunrise and trails were absolutely stunning.',
    image: peopleImage,
    rotate: '-rotate-3',
  },
  {
    name: 'Ahmad Fauzi',
    quote: 'Sunrise was incredible and guides were so helpful. Highly recommended!',
    image: sunriseImage,
    rotate: 'rotate-2',
  },
  {
    name: 'Alya Rahman',
    quote: 'Breathtaking sunrise and amazing guides. Truly unforgettable!',
    image: volcanoImage,
    rotate: 'rotate-0',
  },
  {
    name: 'Rizky Aditya',
    quote: 'Professional guides and stunning views. Loved every moment!',
    image: mountainImage,
    rotate: 'rotate-3',
  },
  {
    name: 'Siti Nurhaliza',
    quote: 'Every moment was magical. Bromo is a must-see!',
    image: trailImage,
    rotate: '-rotate-2',
  },
]

export const bookingSteps = [
  ['Choose a Package', 'Select the tour that best fits your schedule and travel style.'],
  ['Check Availability', 'Pick your preferred date and group size.'],
  ['Make a Reservation', 'Confirm your booking securely online in minutes.'],
  ['Enjoy the Experience', 'Meet your guide and watch the sunrise unfold.'],
]

export const fadeUp = {
  initial: { opacity: 0, y: 46 },
  whileInView: { opacity: 1, y: 0 },
  viewport: { once: true, amount: 0.22, margin: '-10% 0px -10% 0px' },
  transition: { duration: 0.95, ease: [0.16, 1, 0.3, 1] },
}
