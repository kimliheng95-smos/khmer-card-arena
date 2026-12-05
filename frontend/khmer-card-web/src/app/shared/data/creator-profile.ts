export interface CreatorInfoFact {
  labelKh: string;
  labelEn: string;
  value: string;
}

export interface CreatorProfile {
  name: string;
  role: string;
  school: string;
  location: string;
  photoUrl: string;
  projectTitle: string;
  purposeBadge: string;
  purposeNoteKh: string;
  bio: string;
  facts: CreatorInfoFact[];
  techStack: string[];
  gamesBuilt: string[];
}

export const CREATOR_PROFILE: CreatorProfile = {
  name: 'Kim Liheng',
  role: 'Full-Stack Web Developer · Student Creator',
  school: 'SETEC Institute',
  location: 'Phnom Penh, Cambodia',
  photoUrl: 'images/creator-profile.jpg',
  projectTitle: 'Khmer Card Arena',
  purposeBadge: 'Academic Study Project',
  purposeNoteKh:
    'គម្រោងនេះត្រូវបានបង្កើតឡើងក្នុងគោលបំណងសិក្សា ស្រាវជ្រាវ និងការអនុវត្តន៍បច្ចេកវិទ្យា Web Full-Stack តែប៉ុណ្ណោះ មិនមែនជាគេហទំព័រល្បែងស៊ីសងពាណិជ្ជកម្មឡើយ។',
  bio: 'Built to explore real-time WebSocket game rooms, JWT security, responsive Liquid Glass interfaces, and modern cloud deployment workflows.',
  facts: [
    {
      labelKh: 'ឈ្មោះអ្នកបង្កើត',
      labelEn: 'Creator Name',
      value: 'Kim Liheng',
    },
    {
      labelKh: 'សាលា / គ្រឹះស្ថាន',
      labelEn: 'School / Institute',
      value: 'SETEC Institute',
    },
    {
      labelKh: 'ទីតាំង',
      labelEn: 'Location',
      value: 'Phnom Penh, Cambodia',
    },
    {
      labelKh: 'ប្រភេទគម្រោង',
      labelEn: 'Project Type',
      value: 'Real-Time Multiplayer Academic Study App',
    },
    {
      labelKh: 'គោលបំណង',
      labelEn: 'Purpose',
      value: 'Educational & Technology Research Only',
    },
    {
      labelKh: 'ហ្គេមក្នុងប្រព័ន្ធ',
      labelEn: 'Live Arena Modes',
      value: 'Pok Deng PvP · Tien Len · Khmer Dice · Baccarat',
    },
  ],
  techStack: [
    'Angular 21',
    'Tailwind CSS',
    'TypeScript',
    'Spring Boot 4 (Java 17)',
    'STOMP WebSocket',
    'PostgreSQL',
    'JWT Security',
  ],
  gamesBuilt: [
    'Pok Deng PvP (ប៉ោកដេង)',
    'Tien Len (ទៀនលេន ១៣ សន្លឹក)',
    'Khmer Dice / Sic Bo (ទាយគ្រាប់ឡុកឡាក់)',
    'Baccarat (បាការ៉ាត់)',
  ],
};
