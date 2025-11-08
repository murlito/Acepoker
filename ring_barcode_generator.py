#!/usr/bin/env python3
"""
Генератор круглых штрих-кодов с КОНЦЕНТРИЧЕСКИМИ КОЛЬЦАМИ
для игральных карт (52 карты).

Новый дизайн:
- 12 концентрических колец = 12 бит
- Толстое кольцо = 1, Тонкое кольцо = 0
- Черный контур снаружи
- Белый центр
- Проще детекция, не зависит от ротации

Структура данных:
- Маркер (3 бита): 111
- ID карты (6 бит): зашифрованный XOR с секретным ключом
- Контрольная сумма (3 бита): количество единиц в ID % 8

Автор: Replit Agent
Дата: 08.11.2025
"""

from PIL import Image, ImageDraw
import os

# Константы
CODE_SIZE = 400  # Размер изображения (400x400 пикселей)
OUTER_RADIUS = 180  # Внешний радиус БОЛЬШОГО круга
CENTER_RADIUS = 40  # Центральный белый круг
NUM_RINGS = 12  # Количество колец (бит)
THICK_WIDTH = 14  # Ширина толстого кольца (бит 1)
THIN_WIDTH = 8   # Ширина тонкого кольца (бит 0)
BORDER_WIDTH = 6  # Ширина черного контура
SECRET_KEY = 45  # Секретный ключ для шифрования (0-63)

# Карты
RANKS = ['A', '2', '3', '4', '5', '6', '7', '8', '9', '10', 'J', 'Q', 'K']
SUITS = ['S', 'H', 'D', 'C']  # Spades, Hearts, Diamonds, Clubs


def card_to_id(rank, suit):
    """Преобразует карту в уникальный ID (0-51)"""
    rank_idx = RANKS.index(rank)
    suit_idx = SUITS.index(suit)
    return suit_idx * 13 + rank_idx


def encode_data(card_id, secret_key):
    """
    Кодирует ID карты в 12 бит с шифрованием
    
    Структура:
    - Биты 0-2: маркер начала (111)
    - Биты 3-8: зашифрованный ID (6 бит)
    - Биты 9-11: контрольная сумма (3 бита)
    """
    # Шифруем ID с помощью XOR
    encrypted_id = card_id ^ secret_key
    
    # Маркер начала
    bits = [1, 1, 1]
    
    # Добавляем зашифрованный ID (6 бит)
    for i in range(5, -1, -1):
        bits.append((encrypted_id >> i) & 1)
    
    # Вычисляем контрольную сумму (количество единиц в зашифрованном ID)
    checksum = bin(encrypted_id).count('1') % 8
    
    # Добавляем контрольную сумму (3 бита)
    for i in range(2, -1, -1):
        bits.append((checksum >> i) & 1)
    
    return bits


def generate_ring_barcode(rank, suit, secret_key=SECRET_KEY):
    """
    Генерирует БОЛЬШОЙ круглый код с концентрическими кольцами
    
    Дизайн:
    - БОЛЬШОЙ белый круг (OUTER_RADIUS)
    - Черный контур снаружи
    - Внутри: концентрические черные кольца разной толщины
    - Центр белый
    
    Параметры:
    - rank: ранг карты (A, 2-10, J, Q, K)
    - suit: масть (S, H, D, C)
    - secret_key: секретный ключ для шифрования (0-63)
    
    Возвращает:
    - PIL Image объект
    """
    card_id = card_to_id(rank, suit)
    bits = encode_data(card_id, secret_key)
    
    # Создаём изображение с белым фоном
    img = Image.new('RGB', (CODE_SIZE, CODE_SIZE), 'white')
    draw = ImageDraw.Draw(img)
    
    center_x = CODE_SIZE // 2
    center_y = CODE_SIZE // 2
    
    # Рисуем БОЛЬШОЙ белый круг (фон кода)
    draw.ellipse(
        [center_x - OUTER_RADIUS, center_y - OUTER_RADIUS,
         center_x + OUTER_RADIUS, center_y + OUTER_RADIUS],
        fill='white',
        outline='black',
        width=BORDER_WIDTH
    )
    
    # Вычисляем доступное пространство для колец
    available_space = OUTER_RADIUS - CENTER_RADIUS - BORDER_WIDTH
    
    # Рисуем кольца от КРАЯ к центру (чтобы белый фон был виден)
    current_radius = OUTER_RADIUS - BORDER_WIDTH
    
    for i in range(len(bits) - 1, -1, -1):  # Рисуем в обратном порядке
        bit = bits[i]
        
        # Выбираем ширину кольца в зависимости от бита
        ring_width = THICK_WIDTH if bit == 1 else THIN_WIDTH
        
        # Внутренний и внешний радиусы кольца
        outer_r = current_radius
        inner_r = current_radius - ring_width
        
        # Рисуем черное кольцо
        draw.ellipse(
            [center_x - outer_r, center_y - outer_r,
             center_x + outer_r, center_y + outer_r],
            fill='black'
        )
        
        # Рисуем белый внутренний круг (чтобы получилось кольцо)
        draw.ellipse(
            [center_x - inner_r, center_y - inner_r,
             center_x + inner_r, center_y + inner_r],
            fill='white'
        )
        
        # Переходим к следующему кольцу (ближе к центру)
        current_radius = inner_r
    
    # Перерисовываем белый центр поверх всего
    draw.ellipse(
        [center_x - CENTER_RADIUS, center_y - CENTER_RADIUS,
         center_x + CENTER_RADIUS, center_y + CENTER_RADIUS],
        fill='white'
    )
    
    # Перерисовываем черный контур снаружи (поверх всего)
    draw.ellipse(
        [center_x - OUTER_RADIUS, center_y - OUTER_RADIUS,
         center_x + OUTER_RADIUS, center_y + OUTER_RADIUS],
        outline='black',
        width=BORDER_WIDTH,
        fill=None
    )
    
    return img


def generate_all_barcodes(output_dir='ring_barcodes'):
    """
    Генерирует штрих-коды для всех 52 карт
    """
    # Создаём директорию
    os.makedirs(output_dir, exist_ok=True)
    
    print(f"🎴 Генерация кодов с КОНЦЕНТРИЧЕСКИМИ КОЛЬЦАМИ для 52 карт...")
    print(f"🔐 Секретный ключ: {SECRET_KEY} (0b{SECRET_KEY:06b})")
    print(f"💍 Толстое кольцо = 1 ({THICK_WIDTH}px), Тонкое = 0 ({THIN_WIDTH}px)")
    print()
    
    count = 0
    for suit in SUITS:
        for rank in RANKS:
            card_name = f"{rank}{suit}"
            card_id = card_to_id(rank, suit)
            
            # Генерируем код
            img = generate_ring_barcode(rank, suit)
            
            # Сохраняем
            filename = os.path.join(output_dir, f"{card_name}.png")
            img.save(filename)
            
            # Показываем информацию
            bits = encode_data(card_id, SECRET_KEY)
            encrypted_id = card_id ^ SECRET_KEY
            checksum = bin(encrypted_id).count('1') % 8
            
            print(f"✅ {card_name:4s} | ID={card_id:2d} | "
                  f"Encrypted={encrypted_id:2d} (0b{encrypted_id:06b}) | "
                  f"Checksum={checksum} | "
                  f"Bits={''.join(map(str, bits))}")
            
            count += 1
    
    print()
    print(f"🎉 Готово! Сгенерировано {count} кодов в папке '{output_dir}/'")
    print(f"📏 Размер каждого изображения: {CODE_SIZE}x{CODE_SIZE} пикселей")
    print()
    print("📋 Инструкция:")
    print("1. Распечатайте коды (диаметр 2-3 см)")
    print("2. Приклейте в центр каждой карты")
    print("3. Система автоматически распознает карты!")


if __name__ == '__main__':
    # Сохраняем секретный ключ
    with open('SECRET_KEY.txt', 'w') as f:
        f.write(str(SECRET_KEY))
    
    # Генерируем все коды
    generate_all_barcodes()
